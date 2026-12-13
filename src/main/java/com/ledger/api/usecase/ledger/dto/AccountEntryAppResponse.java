package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.AccountEntryLine;

import java.time.Instant;

/** 계정별 원장 한 줄 */
public record AccountEntryAppResponse(
        long entryId,
        long transactionId,
        String eventType,
        String referenceId,
        Instant effectiveAt,
        String direction,
        long amount,
        Instant createdAt
) {
    public static AccountEntryAppResponse from(AccountEntryLine line) {
        return new AccountEntryAppResponse(line.entryId(), line.transactionId(), line.eventType().name(),
                line.referenceId(), line.effectiveAt(), line.direction().name(), line.amount(), line.createdAt());
    }
}
