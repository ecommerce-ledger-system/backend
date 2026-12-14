package com.ledger.api.usecase.ledger.dto;

import java.time.Instant;

/**
 * 원장 직접 기록 요청.
 *
 * @param memberId       충전 회원 id (DEPOSIT_CHARGED)
 * @param adjustmentType 결산 정리 분개 종류 (ADJUSTING_ENTRY)
 * @param fee            PG 수수료 (*_SETTLEMENT_RECEIVED)
 * @param autoReverse    true 면 다음 달 1일 00:00(한국 시간)자 역분개도 함께 기록한다 (ADJUSTING_ENTRY 만)
 */
public record PostLedgerTransactionAppRequest(
        String eventType,
        String eventId,
        String referenceId,
        Instant effectiveAt,
        long amount,
        Long memberId,
        String adjustmentType,
        String memo,
        boolean autoReverse,
        Long fee
) {
    public PostLedgerTransactionAppRequest(String eventType, String eventId, String referenceId, Instant effectiveAt,
                                           long amount, Long memberId, String adjustmentType, String memo) {
        this(eventType, eventId, referenceId, effectiveAt, amount, memberId, adjustmentType, memo, false, null);
    }
}
