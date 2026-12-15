package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.application.port.out.AccountingPeriodRepositoryPort;
import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.ledger.domain.LedgerConcurrentModificationException;
import com.ledger.api.ledger.domain.PeriodBalance;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/** 아웃바운드 어댑터 — {@link AccountingPeriodRepositoryPort} 의 JPA 구현. */
@Component
public class AccountingPeriodPersistenceAdapter implements AccountingPeriodRepositoryPort {

    private final AccountingPeriodJpaRepository periods;
    private final PeriodBalanceJpaRepository balances;

    AccountingPeriodPersistenceAdapter(AccountingPeriodJpaRepository periods, PeriodBalanceJpaRepository balances) {
        this.periods = periods;
        this.balances = balances;
    }

    @Override
    public Optional<AccountingPeriod> findByMonth(YearMonth month) {
        return periods.findByCode(month.toString()).map(AccountingPeriodPersistenceAdapter::toDomain);
    }

    @Override
    public Optional<AccountingPeriod> findLatestClosed() {
        return periods.findFirstByOrderByEndAtDesc().map(AccountingPeriodPersistenceAdapter::toDomain);
    }

    @Override
    public Optional<AccountingPeriod> findLatestClosedEndingAtOrBefore(Instant at) {
        return periods.findFirstByEndAtLessThanEqualOrderByEndAtDesc(at).map(AccountingPeriodPersistenceAdapter::toDomain);
    }

    @Override
    public List<AccountingPeriod> findAll() {
        return periods.findAllByOrderByStartAtDesc().stream().map(AccountingPeriodPersistenceAdapter::toDomain).toList();
    }

    @Override
    public List<PeriodBalance> findBalances(long periodId) {
        return balances.findByPeriodIdOrderByAccountIdAsc(periodId).stream()
                .map(b -> new PeriodBalance(b.getAccountId(), b.getOpeningBalance(), b.getPeriodDebit(),
                        b.getPeriodCredit(), b.getAdjustingDebit(), b.getAdjustingCredit(), b.getClosingDebit(),
                        b.getClosingCredit(), b.getClosingBalance()))
                .toList();
    }

    @Override
    public void deleteClosed(AccountingPeriod period) {
        balances.deleteByPeriodId(period.getId());
        periods.deleteById(period.getId());
        periods.flush();
    }

    @Override
    public AccountingPeriod saveClosed(AccountingPeriod period, List<PeriodBalance> periodBalances) {
        AccountingPeriodJpaEntity saved;
        try {
            saved = periods.saveAndFlush(new AccountingPeriodJpaEntity(period.getCode(), period.getStartAt(),
                    period.getEndAt(), period.getClosedAt()));
        } catch (DataIntegrityViolationException e) {
            throw new LedgerConcurrentModificationException("기간 " + period.getCode(), e);
        }
        balances.saveAllAndFlush(periodBalances.stream()
                .map(b -> new PeriodBalanceJpaEntity(saved.getId(), b.accountId(), b.openingBalance(), b.periodDebit(),
                        b.periodCredit(), b.adjustingDebit(), b.adjustingCredit(), b.closingDebit(), b.closingCredit(),
                        b.closingBalance()))
                .toList());
        return toDomain(saved);
    }

    private static AccountingPeriod toDomain(AccountingPeriodJpaEntity e) {
        return AccountingPeriod.reconstitute(e.getId(), YearMonth.parse(e.getCode()), e.getClosedAt());
    }

    @Override
    public void deleteAll() {
        balances.deleteAllInBatch();
        periods.deleteAllInBatch();
    }
}
