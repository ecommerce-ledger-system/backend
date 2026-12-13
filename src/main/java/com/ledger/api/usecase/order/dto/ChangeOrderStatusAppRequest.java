package com.ledger.api.usecase.order.dto;

/**
 * 주문 상태 변경 유스케이스 입력. 상태는 이름 그대로 받고 도메인이 해석한다.
 *
 * @param memberId 요청한 회원 (구매자 또는 판매자)
 */
public record ChangeOrderStatusAppRequest(
        long orderNo,
        long memberId,
        String status,
        String reason
) {
}
