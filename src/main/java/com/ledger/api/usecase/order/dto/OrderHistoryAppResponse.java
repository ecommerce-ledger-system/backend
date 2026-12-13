package com.ledger.api.usecase.order.dto;

import com.ledger.api.order.domain.OrderHistory;
import com.ledger.api.order.domain.OrderStatus;

import java.time.Instant;

/**
 * 주문 변경 이력 유스케이스 출력. 생성 이력의 fromStatus 는 null 이다.
 */
public record OrderHistoryAppResponse(
        long id,
        long orderNo,
        String fromStatus,
        String toStatus,
        long changedBy,
        String reason,
        Instant createdAt
) {
    public static OrderHistoryAppResponse from(OrderHistory history) {
        OrderStatus from = history.getFromStatus();
        return new OrderHistoryAppResponse(
                history.getId(),
                history.getOrderNo(),
                from == null ? null : from.name(),
                history.getToStatus().name(),
                history.getChangedBy(),
                history.getReason(),
                history.getCreatedAt()
        );
    }
}
