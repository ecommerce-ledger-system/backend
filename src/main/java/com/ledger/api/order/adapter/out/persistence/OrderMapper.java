package com.ledger.api.order.adapter.out.persistence;

import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderHistory;

/** 도메인 모델 ↔ 영속성 엔티티 변환. 어댑터 내부 전용. */
final class OrderMapper {

    private OrderMapper() {
    }

    static Order toDomain(OrderJpaEntity entity) {
        return Order.reconstitute(
                entity.getNo(),
                entity.getBuyerId(),
                entity.getSellerId(),
                entity.getPayMethod(),
                entity.getAmount(),
                entity.getFee(),
                entity.getDepositAmount(),
                entity.getStatus(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    static OrderJpaEntity toNewEntity(Order order) {
        return new OrderJpaEntity(
                order.getBuyerId(),
                order.getSellerId(),
                order.getPayMethod(),
                order.getAmount(),
                order.getFee(),
                order.getDepositAmount(),
                order.getStatus(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }

    static OrderHistory toDomain(OrderHistoryJpaEntity entity) {
        return OrderHistory.reconstitute(
                entity.getId(),
                entity.getOrderNo(),
                entity.getFromStatus(),
                entity.getToStatus(),
                entity.getChangedBy(),
                entity.getReason(),
                entity.getCreatedAt()
        );
    }

    static OrderHistoryJpaEntity toNewEntity(OrderHistory history) {
        return new OrderHistoryJpaEntity(
                history.getOrderNo(),
                history.getFromStatus(),
                history.getToStatus(),
                history.getChangedBy(),
                history.getReason(),
                history.getCreatedAt()
        );
    }
}
