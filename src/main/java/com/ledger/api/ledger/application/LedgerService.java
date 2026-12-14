package com.ledger.api.ledger.application;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.ledger.application.port.out.AccountingPeriodRepositoryPort;
import com.ledger.api.ledger.application.port.out.LedgerAccountRepositoryPort;
import com.ledger.api.ledger.application.port.out.LedgerTransactionRepositoryPort;
import com.ledger.api.ledger.domain.AccountBalance;
import com.ledger.api.ledger.domain.AccountEntryLine;
import com.ledger.api.ledger.domain.AccountRef;
import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerAccountNotFoundException;
import com.ledger.api.ledger.domain.LedgerBalance;
import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.LedgerPeriodClosedException;
import com.ledger.api.ledger.domain.LedgerTransaction;
import com.ledger.api.ledger.domain.LedgerTransactionNotFoundException;
import com.ledger.api.ledger.domain.MemberAccountNotFoundException;
import com.ledger.api.ledger.domain.Posting;
import com.ledger.api.ledger.domain.SystemAccountMissingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Ledger 도메인 서비스: 원장 기록, 전기, 조회.
 *
 * <p>거래·분개 INSERT 와 잔액 갱신(전기)은 같은 트랜잭션이어야 하므로 스스로 트랜잭션을 열지 않고
 * {@link Propagation#MANDATORY} 로 유스케이스의 트랜잭션에 참여만 한다. 주문 유스케이스가 부르면 주문 변경과도 함께 커밋·롤백된다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class LedgerService {

    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);

    private final LedgerAccountRepositoryPort accountRepository;
    private final LedgerTransactionRepositoryPort transactionRepository;
    private final AccountingPeriodRepositoryPort periodRepository;
    private final Clock clock;

    public LedgerService(LedgerAccountRepositoryPort accountRepository,
                         LedgerTransactionRepositoryPort transactionRepository,
                         AccountingPeriodRepositoryPort periodRepository, Clock clock) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.periodRepository = periodRepository;
        this.clock = clock;
    }

    /**
     * 분개 규칙대로 거래와 분개를 기록하고 계정 잔액에 전기한다.
     * 같은 (eventType, eventId) 가 이미 있으면 아무것도 쓰지 않고 기존 거래를 돌려준다.
     *
     * @throws com.ledger.api.ledger.domain.InvalidLedgerRequestException 이벤트에 맞지 않는 입력
     * @throws com.ledger.api.ledger.domain.InsufficientDepositException  회원 예치금이 모자람 (트랜잭션을 롤백해야 한다)
     * @throws LedgerPeriodClosedException                                effectiveAt 이 마감된 기간 (트랜잭션을 롤백해야 한다)
     */
    public LedgerPostResult post(LedgerPostCommand command) {
        var existing = transactionRepository.findByEvent(command.eventType(), command.eventId());
        if (existing.isPresent()) {
            log.info("ledger duplicate event ignored: eventType={}, eventId={}, transactionId={}",
                    command.eventType(), command.eventId(), existing.get().getId());
            return new LedgerPostResult(existing.get(), false);
        }

        List<Posting> postings = LedgerTransaction.postingsOf(command.eventType(), command.input());
        Map<AccountRef, LedgerAccount> accounts = new HashMap<>();
        for (Posting posting : postings) {
            accounts.computeIfAbsent(posting.account(), this::resolve);
        }
        Instant now = Instant.now(clock);
        LedgerTransaction saved = saveAndPost(LedgerTransaction.record(
                command.eventType(), command.eventId(), command.referenceId(), command.effectiveAt(), command.memo(),
                command.input(), ref -> accounts.get(ref).getId(), now), now);
        log.info("ledger posted: transactionId={}, eventType={}, eventId={}, referenceId={}, amount={}",
                saved.getId(), command.eventType(), command.eventId(), command.referenceId(), command.input().amount());
        return new LedgerPostResult(saved, true);
    }

    /**
     * 거래를 역분개한다: 같은 계정·금액에 차변·대변을 바꾼 REVERSAL 거래를 기록하고 잔액에 전기한다.
     * 한 거래는 한 번만 역분개된다. 이미 역분개했으면 아무것도 쓰지 않고 그 역분개를 돌려준다.
     *
     * @param effectiveAt 역분개의 업무상 시각. null 이면 지금. 마감된 기간이면 안 된다
     * @throws LedgerTransactionNotFoundException                         없는 거래
     * @throws com.ledger.api.ledger.domain.InvalidLedgerRequestException 역분개를 다시 역분개하려는 경우
     * @throws com.ledger.api.ledger.domain.InsufficientDepositException  역분개하면 회원 예치금이 0 아래로 내려감
     * @throws LedgerPeriodClosedException                                effectiveAt 이 마감된 기간
     */
    public LedgerPostResult reverse(long transactionId, Instant effectiveAt, String memo) {
        LedgerTransaction original = findTransaction(transactionId);
        var existing = transactionRepository.findByEvent(LedgerEventType.REVERSAL, String.valueOf(transactionId));
        if (existing.isPresent()) {
            log.info("ledger duplicate reversal ignored: originalId={}, reversalId={}", transactionId, existing.get().getId());
            return new LedgerPostResult(existing.get(), false);
        }
        Instant now = Instant.now(clock);
        LedgerTransaction saved = saveAndPost(
                original.reversal(effectiveAt == null ? now : effectiveAt, memo, now), now);
        log.info("ledger reversed: transactionId={}, originalId={}, originalEventType={}, referenceId={}",
                saved.getId(), transactionId, original.getEventType(), original.getReferenceId());
        return new LedgerPostResult(saved, true);
    }

    public LedgerTransaction findTransaction(long transactionId) {
        return transactionRepository.findById(transactionId)
                .orElseThrow(() -> new LedgerTransactionNotFoundException(transactionId));
    }

    /** 거래·분개를 저장하고 계정 잔액에 전기한 뒤, effectiveAt 이 마감된 기간이 아닌지 본다. */
    private LedgerTransaction saveAndPost(LedgerTransaction transaction, Instant now) {
        LedgerTransaction saved = transactionRepository.save(transaction);
        Map<Long, LedgerAccount> byId = findAccountsById(
                saved.balanceDeltas().stream().map(LedgerTransaction.BalanceDelta::accountId).toList());
        // account id 오름차순으로 잠근다 (같은 순서로 잠가야 교착이 생기지 않는다).
        for (LedgerTransaction.BalanceDelta delta : saved.balanceDeltas()) {
            LedgerBalance balance = accountRepository.lockBalance(delta.accountId())
                    .orElseThrow(() -> new SystemAccountMissingException("잔액 account_id=" + delta.accountId()));
            balance.post(byId.get(delta.accountId()), delta.debit(), delta.credit(), now);
            accountRepository.saveBalance(balance);
        }
        // 잔액을 잠근 뒤에 본다: 기간 마감은 시스템 계정 잔액을 모두 잠그고 진행하므로,
        // 마감이 먼저 잠갔다면 여기서 마감 결과를 보고, 이 기록이 먼저 잠갔다면 마감이 이 기록의 커밋을 기다린다.
        requireOpenPeriod(saved.getEffectiveAt());
        return saved;
    }

    /** 회원 예치금 계정. 없으면 만든다 (가입 때 만들지만, 그 전 회원은 처음 쓸 때 만든다). */
    public LedgerAccount ensureMemberAccount(long memberId) {
        return accountRepository.findMemberAccount(memberId).orElseGet(() -> {
            LedgerAccount created = accountRepository.create(LedgerAccount.memberDeposit(memberId, Instant.now(clock)));
            log.info("member ledger account created: memberId={}, accountId={}, code={}",
                    memberId, created.getId(), created.getCode());
            return created;
        });
    }

    public PageResult<LedgerTransaction> findTransactions(String referenceId, LedgerEventType eventType,
                                                          PageQuery pageQuery) {
        return transactionRepository.findAll(referenceId, eventType, pageQuery);
    }

    /**
     * 시산표: 모든 계정의 차변·대변 합계와 잔액. 시스템 계정 먼저, 코드 순.
     *
     * @param adjusted true 면 수정 후(지금 잔액), false 면 결산 정리 분개를 뺀 수정 전 잔액
     */
    public List<AccountBalance> trialBalance(boolean adjusted) {
        List<AccountBalance> all = accountRepository.findAllAccountBalances();
        if (!adjusted) {
            Map<Long, LedgerTransaction.BalanceDelta> adjustments = transactionRepository
                    .sumByAccount(LedgerEventType.ADJUSTING_ENTRY).stream()
                    .collect(Collectors.toMap(LedgerTransaction.BalanceDelta::accountId, Function.identity()));
            all = all.stream().map(a -> {
                LedgerTransaction.BalanceDelta adj = adjustments.get(a.account().getId());
                return adj == null ? a
                        : new AccountBalance(a.account(), a.balance().without(a.account(), adj.debit(), adj.credit()));
            }).toList();
        }
        return all.stream().sorted(AccountBalance.DISPLAY_ORDER).toList();
    }

    public AccountBalance findMemberAccount(long memberId) {
        LedgerAccount account = accountRepository.findMemberAccount(memberId)
                .orElseThrow(() -> new MemberAccountNotFoundException(memberId));
        return findAccount(account.getId());
    }

    public AccountBalance findAccount(long accountId) {
        return accountRepository.findAccountBalance(accountId)
                .orElseThrow(() -> new LedgerAccountNotFoundException(accountId));
    }

    /** 계정별 원장, 최신 순 */
    public PageResult<AccountEntryLine> findAccountEntries(long accountId, PageQuery pageQuery) {
        findAccount(accountId);
        return transactionRepository.findEntriesOfAccount(accountId, pageQuery);
    }

    /** 분개에 계정 코드·이름을 붙일 때 쓴다 */
    public Map<Long, LedgerAccount> findAccountsById(Collection<Long> accountIds) {
        return accountRepository.findAllById(accountIds).stream()
                .collect(Collectors.toMap(LedgerAccount::getId, Function.identity()));
    }

    /** effectiveAt 이 마감된 기간에 속하면 기록하지 않는다 (트랜잭션을 롤백해야 한다). */
    private void requireOpenPeriod(Instant effectiveAt) {
        periodRepository.findLatestClosed()
                .map(AccountingPeriod::getEndAt)
                .filter(effectiveAt::isBefore)
                .ifPresent(closedThrough -> {
                    throw new LedgerPeriodClosedException(effectiveAt, closedThrough);
                });
    }

    private LedgerAccount resolve(AccountRef ref) {
        return switch (ref) {
            case AccountRef.System system -> accountRepository.findByCode(system.account().code())
                    .orElseThrow(() -> new SystemAccountMissingException("account_code=" + system.account().code()));
            case AccountRef.Member member -> ensureMemberAccount(member.memberId());
        };
    }
}
