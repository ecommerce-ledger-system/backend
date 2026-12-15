package com.ledger.api.ledger.application;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.ledger.application.port.out.AccountingPeriodRepositoryPort;
import com.ledger.api.ledger.application.port.out.LedgerAccountRepositoryPort;
import com.ledger.api.ledger.application.port.out.LedgerTransactionRepositoryPort;
import com.ledger.api.ledger.domain.AccountMovement;
import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.ledger.domain.ClosingLine;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerPeriodCloseRejectedException;
import com.ledger.api.ledger.domain.LedgerTransaction;
import com.ledger.api.ledger.domain.PeriodBalance;
import com.ledger.api.ledger.domain.PeriodTrialBalance;
import com.ledger.api.ledger.domain.PostingInput;
import com.ledger.api.ledger.domain.SystemAccount;
import com.ledger.api.ledger.domain.SystemAccountMissingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 회계 기간 도메인 서비스: 월 마감과 기간 시산표.
 *
 * <p>기간 잔액은 원장 분개를 effectiveAt 으로 나눠 집계한다 (ledger_balances 를 복사하지 않는다).
 * 기간은 오래된 것부터 차례로 마감하며, 마감된 기간으로는 거래를 기록할 수 없다 ({@link LedgerService#post}).
 * 스스로 트랜잭션을 열지 않고 {@link Propagation#MANDATORY} 로 유스케이스의 트랜잭션에 참여만 한다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class LedgerPeriodService {

    private static final Logger log = LoggerFactory.getLogger(LedgerPeriodService.class);

    private final AccountingPeriodRepositoryPort periodRepository;
    private final LedgerAccountRepositoryPort accountRepository;
    private final LedgerTransactionRepositoryPort transactionRepository;
    private final LedgerService ledgerService;
    private final Clock clock;

    public LedgerPeriodService(AccountingPeriodRepositoryPort periodRepository,
                               LedgerAccountRepositoryPort accountRepository,
                               LedgerTransactionRepositoryPort transactionRepository,
                               LedgerService ledgerService, Clock clock) {
        this.periodRepository = periodRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerService = ledgerService;
        this.clock = clock;
    }

    /**
     * 기간을 마감한다: 마감 분개로 손익 계정을 이익잉여금(3100)으로 넘기고, 계정별 기초 잔액·분개 합계·기말 잔액을
     * 저장하고, 이후 이 기간으로의 기록을 막는다.
     *
     * <p>동시에 기록 중인 거래와 겹치지 않도록 먼저 시스템 계정 잔액을 모두 잠근다. 모든 분개 규칙은 시스템 계정을
     * 하나 이상 쓰므로, 잠근 뒤에는 커밋 안 된 기록이 없고 새 기록은 마감이 끝날 때까지 기다린다.
     *
     * @throws LedgerPeriodCloseRejectedException 끝나지 않은 기간, 이미 마감된 기간, 앞 기간에 마감 안 된 거래가 있는 경우
     */
    public PeriodTrialBalance close(YearMonth month) {
        AccountingPeriod period = AccountingPeriod.close(month, Instant.now(clock));
        lockSystemBalances();

        if (periodRepository.findByMonth(month).isPresent()) {
            throw new LedgerPeriodCloseRejectedException(month + " 기간은 이미 마감되었습니다.");
        }
        Optional<AccountingPeriod> latest = periodRepository.findLatestClosed();
        Instant closedThrough = latest.map(AccountingPeriod::getEndAt).orElse(null);
        if (closedThrough != null && period.getStartAt().isBefore(closedThrough)) {
            throw new LedgerPeriodCloseRejectedException(month + " 기간은 이미 마감된 기간("
                    + latest.get().getCode() + " 까지)에 포함됩니다.");
        }
        // 마감선과 이 기간 사이에 거래가 있으면 그 달부터 마감해야 기초 잔액이 맞는다.
        transactionRepository.findEarliestEffectiveAt(closedThrough, period.getStartAt()).ifPresent(at -> {
            throw new LedgerPeriodCloseRejectedException(AccountingPeriod.monthOf(at)
                    + " 기간에 마감되지 않은 거래가 있습니다. 그 기간부터 차례로 마감하세요.");
        });

        Map<Long, Long> opening = latest.map(this::closingBalancesOf).orElse(Map.of());
        postClosingEntry(period, compute(opening,
                transactionRepository.sumByAccount(period.getStartAt(), period.getEndAt())));
        List<PeriodBalance> balances = compute(opening,
                transactionRepository.sumByAccount(period.getStartAt(), period.getEndAt()));
        AccountingPeriod saved = periodRepository.saveClosed(period, balances);
        log.info("ledger period closed: period={}, accounts={}", saved.getCode(), balances.size());
        return trialBalanceOf(month, true, saved.getClosedAt(), balances);
    }

    /**
     * 가장 최근에 마감한 기간의 마감을 취소한다: 저장한 기간 잔액과 기간을 지우고, 마감 분개를 역분개해 손익 계정 잔액을
     * 되살린다. 역분개는 마감 분개와 같은 시각(기간 끝 1µs 전)이라 그 기간 안에서 상쇄된다. 이후 그 기간으로 다시 기록할 수
     * 있고, 다시 마감하면 마감 분개를 새로 기록한다.
     *
     * <p>마감과 같은 이유로 시스템 계정 잔액을 모두 잠그고 진행한다. 앞 기간은 취소할 수 없다 — 뒤 기간의 기초 잔액이 그
     * 기간의 기말 잔액이기 때문이다. 최근 것부터 차례로 취소한다.
     *
     * @throws LedgerPeriodCloseRejectedException 마감되지 않은 기간, 가장 최근에 마감한 기간이 아닌 경우
     */
    public PeriodTrialBalance reopen(YearMonth month) {
        lockSystemBalances();
        AccountingPeriod period = periodRepository.findByMonth(month).orElseThrow(() ->
                new LedgerPeriodCloseRejectedException(month + " 기간은 마감되지 않았습니다."));
        AccountingPeriod latest = periodRepository.findLatestClosed().orElseThrow();
        if (!latest.getId().equals(period.getId())) {
            throw new LedgerPeriodCloseRejectedException("가장 최근에 마감한 기간(" + latest.getCode()
                    + ")부터 차례로 마감을 취소하세요.");
        }
        // 먼저 지워야 마감선이 물러나 이 기간 날짜로 역분개를 기록할 수 있다.
        periodRepository.deleteClosed(period);
        List<LedgerTransaction> closingEntries = closingEntriesOf(period);
        for (LedgerTransaction closing : closingEntries) {
            // 이미 역분개한 마감 분개(앞선 마감 취소)는 그대로 돌려받는다.
            ledgerService.reverse(closing.getId(), closing.getEffectiveAt(), period.getCode() + " 마감 취소");
        }
        log.info("ledger period reopened: period={}, closingEntries={}", period.getCode(), closingEntries.size());
        return trialBalance(month);
    }

    /**
     * 기간 시산표. 마감된 기간은 저장된 잔액을, 아니면 직전 마감 잔액과 분개로 그때그때 계산한다.
     */
    public PeriodTrialBalance trialBalance(YearMonth month) {
        Optional<AccountingPeriod> stored = periodRepository.findByMonth(month);
        if (stored.isPresent()) {
            AccountingPeriod period = stored.get();
            return trialBalanceOf(month, true, period.getClosedAt(), periodRepository.findBalances(period.getId()));
        }
        Instant start = AccountingPeriod.startOf(month);
        Instant end = AccountingPeriod.endOf(month);
        Optional<AccountingPeriod> base = periodRepository.findLatestClosedEndingAtOrBefore(start);

        // 기초 잔액 = 직전 마감 잔액 + 그 뒤부터 이 기간 시작 전까지의 분개
        Map<Long, Long> baseClosing = base.map(this::closingBalancesOf).orElse(Map.of());
        List<AccountMovement> beforeStart = transactionRepository.sumByAccount(
                base.map(AccountingPeriod::getEndAt).orElse(null), start);
        Map<Long, LedgerAccount> accounts = accountsOf(baseClosing.keySet(), beforeStart);
        Map<Long, Long> opening = new HashMap<>(baseClosing);
        for (AccountMovement m : beforeStart) {
            opening.merge(m.accountId(), accounts.get(m.accountId()).balanceChange(m.debit(), m.credit()), Math::addExact);
        }

        boolean closed = periodRepository.findLatestClosed()
                .map(latest -> !end.isAfter(latest.getEndAt()))
                .orElse(false);
        return trialBalanceOf(month, closed, null, compute(opening, transactionRepository.sumByAccount(start, end)));
    }

    /** 마감한 기간, 최신 순 */
    public List<AccountingPeriod> findClosedPeriods() {
        return periodRepository.findAll();
    }

    /** 시스템 계정 잔액을 account id 오름차순으로 잠근다 (전기와 같은 순서라 교착이 생기지 않는다). */
    private void lockSystemBalances() {
        List<Long> ids = Arrays.stream(SystemAccount.values())
                .map(s -> accountRepository.findByCode(s.code())
                        .orElseThrow(() -> new SystemAccountMissingException("account_code=" + s.code())).getId())
                .sorted()
                .toList();
        for (Long id : ids) {
            accountRepository.lockBalance(id)
                    .orElseThrow(() -> new SystemAccountMissingException("잔액 account_id=" + id));
        }
    }

    /**
     * 마감 분개: 마감 직전 손익 계정 잔액을 0 으로 만들고 순이익을 이익잉여금으로 넘긴다. 잔액이 모두 0 이면 기록하지 않는다.
     * 기간의 마지막 순간(끝 1µs 전)으로 기록해 이 기간에 들어가게 한다. 마감선 확인은 아직 이 기간을 막지 않는다.
     */
    private void postClosingEntry(AccountingPeriod period, List<PeriodBalance> preClosing) {
        Map<Long, LedgerAccount> accounts = accountsOf(
                preClosing.stream().map(PeriodBalance::accountId).collect(Collectors.toSet()), List.of());
        List<ClosingLine> lines = new ArrayList<>();
        for (PeriodBalance balance : preClosing) {
            LedgerAccount account = accounts.get(balance.accountId());
            if (balance.closingBalance() != 0 && ClosingLine.isIncomeStatementAccount(account.getType())) {
                // 손익 계정은 모두 시스템 계정이다
                SystemAccount system = SystemAccount.ofCode(account.getCode()).orElseThrow(() ->
                        new SystemAccountMissingException("손익 계정이 시스템 계정이 아닙니다: " + account.getCode()));
                lines.add(new ClosingLine(system, balance.closingBalance()));
            }
        }
        if (lines.isEmpty()) {
            return;
        }
        // 마감 취소 뒤 다시 마감할 수 있으므로 eventId 에 차수를 붙인다 (period:2026-11:1, :2, ...).
        String reference = referenceOf(period);
        String eventId = reference + ":" + (closingEntriesOf(period).size() + 1);
        ledgerService.post(new LedgerPostCommand(LedgerEventType.CLOSING_ENTRY, eventId, reference,
                period.getEndAt().minus(1, ChronoUnit.MICROS), PostingInput.closing(lines),
                period.getCode() + " 마감 분개"));
    }

    private static String referenceOf(AccountingPeriod period) {
        return "period:" + period.getCode();
    }

    /** 이 기간의 마감 분개들 (마감 취소 뒤 다시 마감하면 여럿이다) */
    private List<LedgerTransaction> closingEntriesOf(AccountingPeriod period) {
        return ledgerService.findTransactions(referenceOf(period), LedgerEventType.CLOSING_ENTRY,
                PageQuery.of(0, 100)).content();
    }

    private Map<Long, Long> closingBalancesOf(AccountingPeriod period) {
        return periodRepository.findBalances(period.getId()).stream()
                .collect(Collectors.toMap(PeriodBalance::accountId, PeriodBalance::closingBalance));
    }

    /** 기초 잔액 + 기간 분개 → 기간 잔액. 기초 잔액도 분개도 없는 계정은 뺀다. */
    private List<PeriodBalance> compute(Map<Long, Long> opening, List<AccountMovement> movements) {
        Map<Long, AccountMovement> byAccount = movements.stream()
                .collect(Collectors.toMap(AccountMovement::accountId, Function.identity()));
        Map<Long, LedgerAccount> accounts = accountsOf(opening.keySet(), movements);
        return accounts.values().stream()
                .map(account -> PeriodBalance.of(account, opening.getOrDefault(account.getId(), 0L),
                        byAccount.getOrDefault(account.getId(), AccountMovement.none(account.getId()))))
                .filter(b -> !b.isEmpty())
                .sorted((a, b) -> Long.compare(a.accountId(), b.accountId()))
                .toList();
    }

    /** 계정 id 들의 계정. 하나라도 없으면 데이터가 깨진 것이다. */
    private Map<Long, LedgerAccount> accountsOf(Set<Long> ids, List<AccountMovement> movements) {
        Set<Long> all = new HashSet<>(ids);
        movements.forEach(m -> all.add(m.accountId()));
        Map<Long, LedgerAccount> found = all.isEmpty() ? Map.of() : accountRepository.findAllById(all).stream()
                .collect(Collectors.toMap(LedgerAccount::getId, Function.identity()));
        if (found.size() != all.size()) {
            all.removeAll(found.keySet());
            throw new SystemAccountMissingException("account_id=" + all);
        }
        return found;
    }

    private PeriodTrialBalance trialBalanceOf(YearMonth month, boolean closed, Instant closedAt,
                                              List<PeriodBalance> balances) {
        Map<Long, LedgerAccount> accounts = accountsOf(
                balances.stream().map(PeriodBalance::accountId).collect(Collectors.toSet()), List.of());
        return new PeriodTrialBalance(month, closed, closedAt, balances.stream()
                .map(b -> new PeriodTrialBalance.Line(accounts.get(b.accountId()), b))
                .toList());
    }

    /**
     * 원장을 처음 상태로 되돌린다: 마감 기간, 거래·분개, 회원 예치금 계정을 지우고 시스템 계정 잔액을 0 으로 만든다.
     * 시스템 계정은 남긴다. 마감처럼 시스템 계정 잔액을 먼저 잠가 진행 중인 기록과 겹치지 않게 한다. 데모 데이터 초기화에만 쓴다.
     */
    public void deleteAll() {
        lockSystemBalances();
        periodRepository.deleteAll();
        transactionRepository.deleteAll();
        accountRepository.deleteMemberAccountsAndResetBalances(Instant.now(clock));
        log.info("ledger reset: periods, transactions and member accounts deleted, system balances set to 0");
    }
}
