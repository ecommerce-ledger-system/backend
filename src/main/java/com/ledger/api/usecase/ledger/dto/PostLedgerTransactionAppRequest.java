package com.ledger.api.usecase.ledger.dto;

import java.time.Instant;

/**
 * 원장 직접 기록 요청.
 *
 * @param memberId       충전 회원 id (DEPOSIT_CHARGED)
 * @param adjustmentType 결산 정리 분개 종류 (ADJUSTING_ENTRY)
 */
public record PostLedgerTransactionAppRequest(
        String eventType,
        String eventId,
        String referenceId,
        Instant effectiveAt,
        long amount,
        Long memberId,
        String adjustmentType,
        String memo
) {
}
