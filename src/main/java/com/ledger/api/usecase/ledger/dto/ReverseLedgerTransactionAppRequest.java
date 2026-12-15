package com.ledger.api.usecase.ledger.dto;

import java.time.Instant;

/**
 * 역분개 요청.
 *
 * @param effectiveAt 역분개의 업무상 시각. null 이면 지금
 * @param memo        null 이면 없음
 */
public record ReverseLedgerTransactionAppRequest(long transactionId, Instant effectiveAt, String memo) {
}
