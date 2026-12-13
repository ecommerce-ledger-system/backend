package com.ledger.api.ledger.domain;

/**
 * 분개 규칙에 넣는 값. 이벤트마다 필요한 값이 다르다 ({@link LedgerEventType#validate(PostingInput)}).
 *
 * @param amount         금액 (원): 결제 금액, 충전 금액 등
 * @param fee            판매수수료 (PURCHASE_CONFIRMED)
 * @param sellerId       판매자 회원 id (PURCHASE_CONFIRMED)
 * @param buyerId        구매자 회원 id (예치금 관련, 계좌이체 결제 취소)
 * @param memberId       충전 회원 id (DEPOSIT_CHARGED)
 * @param adjustmentType 결산 정리 분개 종류 (ADJUSTING_ENTRY)
 */
public record PostingInput(
        long amount,
        Long fee,
        Long sellerId,
        Long buyerId,
        Long memberId,
        AdjustmentType adjustmentType
) {
    public static PostingInput of(long amount) {
        return new PostingInput(amount, null, null, null, null, null);
    }

    public PostingInput withBuyer(long buyerId) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType);
    }

    public PostingInput withSale(long sellerId, long fee) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType);
    }

    public PostingInput withMember(long memberId) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType);
    }

    public PostingInput withAdjustment(AdjustmentType adjustmentType) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType);
    }
}
