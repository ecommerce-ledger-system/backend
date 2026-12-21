package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * 원장에 기록할 업무 이벤트 하나.
 *
 * @param eventId     같은 (eventType, eventId) 는 원장에 한 번만 기록된다 (예: order:1, order_history:3)
 * @param referenceId 업무 대상 (예: order:1)
 * @param effectiveAt 업무상 발생 시각
 * @param amount      금액 (원)
 * @param fee         판매수수료(PURCHASE_CONFIRMED) 또는 PG 수수료(*_SETTLEMENT_*)
 * @param sellerId    판매자 회원 id (PURCHASE_CONFIRMED)
 * @param buyerId     구매자 회원 id (예치금 관련, 계좌이체 결제 취소)
 */
public record LedgerEvent(
        LedgerEventType eventType,
        String eventId,
        String referenceId,
        Instant effectiveAt,
        long amount,
        Long fee,
        Long sellerId,
        Long buyerId
) {
    public LedgerEvent {
        Objects.requireNonNull(eventType, "eventType은 필수입니다.");
        Objects.requireNonNull(eventId, "eventId는 필수입니다.");
        Objects.requireNonNull(referenceId, "referenceId는 필수입니다.");
        Objects.requireNonNull(effectiveAt, "effectiveAt은 필수입니다.");
    }

    public static LedgerEvent of(LedgerEventType eventType, String eventId, String referenceId, Instant effectiveAt,
                                 long amount) {
        return new LedgerEvent(eventType, eventId, referenceId, effectiveAt, amount, null, null, null);
    }

    public LedgerEvent withBuyer(long buyerId) {
        return new LedgerEvent(eventType, eventId, referenceId, effectiveAt, amount, fee, sellerId, buyerId);
    }

    public LedgerEvent withSale(long sellerId, long fee) {
        return new LedgerEvent(eventType, eventId, referenceId, effectiveAt, amount, fee, sellerId, buyerId);
    }

    public LedgerEvent withFee(long fee) {
        return new LedgerEvent(eventType, eventId, referenceId, effectiveAt, amount, fee, sellerId, buyerId);
    }
}
