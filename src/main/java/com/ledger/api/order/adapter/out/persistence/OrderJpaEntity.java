package com.ledger.api.order.adapter.out.persistence;

import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.order.domain.PayMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/**
 * 영속성 전용 모델. 금액과 당사자는 만든 뒤 바뀌지 않고, 상태와 수정 시각만 바뀐다.
 */
@Entity
@Table(name = "orders")
public class OrderJpaEntity {

    /** 주문 번호 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "no")
    private Long no;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private long buyerId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private long sellerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_method", nullable = false, updatable = false, length = 30)
    private PayMethod payMethod;

    /** 수수료를 뺀 금액 */
    @Column(nullable = false, updatable = false)
    private long amount;

    @Column(nullable = false, updatable = false)
    private long fee;

    @Column(name = "deposit_amount", nullable = false, updatable = false)
    private long depositAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status;

    /** 낙관적 락 */
    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OrderJpaEntity() {
    }

    OrderJpaEntity(long buyerId, long sellerId, PayMethod payMethod, long amount, long fee, long depositAmount,
                   OrderStatus status, Instant createdAt, Instant updatedAt) {
        this.buyerId = buyerId;
        this.sellerId = sellerId;
        this.payMethod = payMethod;
        this.amount = amount;
        this.fee = fee;
        this.depositAmount = depositAmount;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** 바뀔 수 있는 값은 상태와 수정 시각뿐이다. */
    void changeStatus(OrderStatus status, Instant updatedAt) {
        this.status = status;
        this.updatedAt = updatedAt;
    }

    Long getNo() {
        return no;
    }

    long getBuyerId() {
        return buyerId;
    }

    long getSellerId() {
        return sellerId;
    }

    PayMethod getPayMethod() {
        return payMethod;
    }

    long getAmount() {
        return amount;
    }

    long getFee() {
        return fee;
    }

    long getDepositAmount() {
        return depositAmount;
    }

    OrderStatus getStatus() {
        return status;
    }

    Long getVersion() {
        return version;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
