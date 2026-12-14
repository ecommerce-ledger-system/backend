package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.AccountingPeriod;

import java.time.Instant;

/** 마감한 회계 기간. [startAt, endAt) */
public record AccountingPeriodAppResponse(String period, Instant startAt, Instant endAt, Instant closedAt) {

    public static AccountingPeriodAppResponse from(AccountingPeriod p) {
        return new AccountingPeriodAppResponse(p.getCode(), p.getStartAt(), p.getEndAt(), p.getClosedAt());
    }
}
