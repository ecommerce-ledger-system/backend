package com.ledger.api.usecase.order.dto;

import com.ledger.api.order.domain.Order;

import java.time.Instant;

/**
 * 주문 유스케이스 출력. 도메인 모델 {@link Order} 는 이 타입에서 멈춘다. enum 은 이름으로 내보낸다.
 */
public record OrderAppResponse(
        long no,
        long buyerId,
        long sellerId,
        String payMethod,
        long amount,
        long fee,
        long totalAmount,
        long depositAmount,
        long paymentAmount,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
    public static OrderAppResponse from(Order order) {
        return new OrderAppResponse(
                order.getNo(),
                order.getBuyerId(),
                order.getSellerId(),
                order.getPayMethod().name(),
                order.getAmount(),
                order.getFee(),
                order.getTotalAmount(),
                order.getDepositAmount(),
                order.getPaymentAmount(),
                order.getStatus().name(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }
}
