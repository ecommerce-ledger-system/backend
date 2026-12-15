package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.PeriodTrialBalance;

import java.time.Instant;
import java.util.List;

/** 기간 시산표. accounts 는 기초 잔액이나 그 기간 분개가 있는 계정만, 시스템 계정 먼저 코드 순. */
public record PeriodTrialBalanceAppResponse(
        String period,
        Instant startAt,
        Instant endAt,
        boolean closed,
        Instant closedAt,
        long netIncome,
        List<PeriodAccountBalanceAppResponse> accounts
) {
    public static PeriodTrialBalanceAppResponse from(PeriodTrialBalance t) {
        return new PeriodTrialBalanceAppResponse(t.month().toString(), t.startAt(), t.endAt(), t.closed(), t.closedAt(), t.netIncome(),
                t.accounts().stream().map(PeriodAccountBalanceAppResponse::from).toList());
    }
}
