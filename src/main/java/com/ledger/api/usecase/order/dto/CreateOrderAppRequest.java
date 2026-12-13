package com.ledger.api.usecase.order.dto;

/**
 * 주문 생성 유스케이스 입력. 결제수단은 이름 그대로 받고 도메인이 해석한다.
 *
 * @param buyerId       요청한 회원 (구매자)
 * @param paymentAmount 결제수단으로 낼 금액
 * @param depositAmount 회원 예치금으로 낼 금액
 */
public record CreateOrderAppRequest(
        long buyerId,
        long sellerId,
        String payMethod,
        long paymentAmount,
        long depositAmount
) {
}
