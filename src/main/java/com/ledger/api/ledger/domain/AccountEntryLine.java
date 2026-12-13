package com.ledger.api.ledger.domain;

import java.time.Instant;

/** 계정별 원장의 한 줄: 한 계정의 분개와 그 분개가 속한 거래 */
public record AccountEntryLine(
        long entryId,
        long transactionId,
        LedgerEventType eventType,
        String referenceId,
        Instant effectiveAt,
        Direction direction,
        long amount,
        Instant createdAt
) {
}
