package com.ledger.api.order.adapter.out.persistence;

import com.ledger.api.order.domain.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 영속성 전용 모델. 이력은 INSERT 만 하므로 모든 컬럼이 updatable = false 다.
 */
@Entity
@Table(
        name = "order_histories",
        indexes = @Index(name = "ix_order_histories_order", columnList = "order_no, id")
)
public class OrderHistoryJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", nullable = false, updatable = false)
    private long orderNo;

    /** 생성 이력은 null */
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", updatable = false, length = 30)
    private OrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, updatable = false, length = 30)
    private OrderStatus toStatus;

    /** 변경한 회원 id */
    @Column(name = "changed_by", nullable = false, updatable = false)
    private long changedBy;

    @Column(updatable = false, length = 255)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderHistoryJpaEntity() {
    }

    OrderHistoryJpaEntity(long orderNo, OrderStatus fromStatus, OrderStatus toStatus, long changedBy,
                          String reason, Instant createdAt) {
        this.orderNo = orderNo;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    Long getId() {
        return id;
    }

    long getOrderNo() {
        return orderNo;
    }

    OrderStatus getFromStatus() {
        return fromStatus;
    }

    OrderStatus getToStatus() {
        return toStatus;
    }

    long getChangedBy() {
        return changedBy;
    }

    String getReason() {
        return reason;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
