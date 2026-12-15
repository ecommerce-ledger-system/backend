package com.ledger.api.ledger.application.port.out;

import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.ledger.domain.PeriodBalance;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/**
 * 아웃바운드 포트 — 마감한 회계 기간과 기간별 잔액 저장소. 마감할 때 INSERT 만 한다.
 */
public interface AccountingPeriodRepositoryPort {

    Optional<AccountingPeriod> findByMonth(YearMonth month);

    /** 가장 최근에 끝나는 마감 기간. 그 끝이 원장의 마감선(closedThrough)이다. */
    Optional<AccountingPeriod> findLatestClosed();

    /** {@code at} 이전에 끝나는(끝 ≤ at) 마감 기간 중 가장 최근 것 */
    Optional<AccountingPeriod> findLatestClosedEndingAtOrBefore(Instant at);

    /** 마감한 기간, 최신 순 */
    List<AccountingPeriod> findAll();

    /** 기간의 계정별 잔액. 행이 없는 계정은 모두 0 이다. */
    List<PeriodBalance> findBalances(long periodId);

    /**
     * 마감한 기간과 그 기간 잔액을 함께 저장한다.
     *
     * @throws com.ledger.api.ledger.domain.LedgerConcurrentModificationException 같은 기간이 동시에 마감된 경우
     */
    AccountingPeriod saveClosed(AccountingPeriod period, List<PeriodBalance> balances);

    /** 마감 취소: 기간과 그 기간 잔액을 지운다. 지운 뒤에는 마감선이 직전 마감 기간의 끝으로 돌아간다. */
    void deleteClosed(AccountingPeriod period);

    /** 마감한 기간과 기간별 잔액을 모두 지운다. 데모 데이터 초기화에만 쓴다. */
    void deleteAll();
}
