package com.ledger.api.ledger.domain;

import java.util.List;

/**
 * 분개 규칙에 넣는 값. 이벤트마다 필요한 값이 다르다 ({@link LedgerEventType#validate(PostingInput)}).
 *
 * @param amount         금액 (원): 결제 금액, 충전 금액 등. 마감 분개는 차변 합
 * @param fee            판매수수료 (PURCHASE_CONFIRMED), PG 수수료 (*_SETTLEMENT_RECEIVED, *_SETTLEMENT_CANCELLED)
 * @param sellerId       판매자 회원 id (PURCHASE_CONFIRMED)
 * @param buyerId        구매자 회원 id (예치금 관련, 계좌이체 결제 취소)
 * @param memberId       충전 회원 id (DEPOSIT_CHARGED)
 * @param adjustmentType 결산 정리 분개 종류 (ADJUSTING_ENTRY)
 * @param closingLines   0 으로 만들 손익 계정과 잔액 (CLOSING_ENTRY)
 */
public record PostingInput(
        long amount,
        Long fee,
        Long sellerId,
        Long buyerId,
        Long memberId,
        AdjustmentType adjustmentType,
        List<ClosingLine> closingLines
) {
    public PostingInput {
        closingLines = closingLines == null ? null : List.copyOf(closingLines);
    }

    public PostingInput(long amount, Long fee, Long sellerId, Long buyerId, Long memberId,
                        AdjustmentType adjustmentType) {
        this(amount, fee, sellerId, buyerId, memberId, adjustmentType, null);
    }

    public static PostingInput of(long amount) {
        return new PostingInput(amount, null, null, null, null, null, null);
    }

    /** 마감 분개 입력. amount 는 분개의 차변 합이다. 0 이 아닌 잔액이 없으면 amount 가 0 이다 (기록하지 않는다). */
    public static PostingInput closing(List<ClosingLine> lines) {
        long debit = LedgerEventType.closingPostings(lines).stream()
                .filter(p -> p.direction() == Direction.DEBIT)
                .mapToLong(Posting::amount)
                .sum();
        return new PostingInput(debit, null, null, null, null, null, lines);
    }

    public PostingInput withBuyer(long buyerId) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType, closingLines);
    }

    public PostingInput withSale(long sellerId, long fee) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType, closingLines);
    }

    public PostingInput withMember(long memberId) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType, closingLines);
    }

    public PostingInput withFee(long fee) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType, closingLines);
    }

    public PostingInput withAdjustment(AdjustmentType adjustmentType) {
        return new PostingInput(amount, fee, sellerId, buyerId, memberId, adjustmentType, closingLines);
    }
}
