package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;

/** 주문 변경 이력. 한 번 남기면 바꾸지 않는다. */
public class OrderHistory {

    public static final int MAX_REASON_LENGTH = 255;

    private final Long id;
    private final long orderNo;
    /** 생성 이력은 null */
    private final OrderStatus fromStatus;
    private final OrderStatus toStatus;
    /** 변경한 회원 id */
    private final long changedBy;
    private final String reason;
    private final Instant createdAt;

    private OrderHistory(Long id, long orderNo, OrderStatus fromStatus, OrderStatus toStatus,
                         long changedBy, String reason, Instant createdAt) {
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new InvalidInputException("reason은 " + MAX_REASON_LENGTH + "자를 넘을 수 없습니다.");
        }
        this.id = id;
        this.orderNo = orderNo;
        this.fromStatus = fromStatus;
        this.toStatus = Objects.requireNonNull(toStatus, "toStatus는 필수입니다.");
        this.changedBy = changedBy;
        this.reason = reason;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
    }

    /** 주문 생성 이력. 구매자가 만든 것으로 남긴다. */
    public static OrderHistory created(Order order) {
        Objects.requireNonNull(order.getNo(), "저장된 주문이어야 합니다.");
        return new OrderHistory(null, order.getNo(), null, order.getStatus(), order.getBuyerId(), null,
                order.getCreatedAt());
    }

    /** 상태 변경 이력. */
    public static OrderHistory changed(Order order, OrderStatus from, long changedBy, String reason) {
        Objects.requireNonNull(order.getNo(), "저장된 주문이어야 합니다.");
        return new OrderHistory(null, order.getNo(), from, order.getStatus(), changedBy, reason,
                order.getUpdatedAt());
    }

    /** 저장소에서 읽어온 상태를 되살린다. 어댑터에서만 사용한다. */
    public static OrderHistory reconstitute(Long id, long orderNo, OrderStatus fromStatus, OrderStatus toStatus,
                                            long changedBy, String reason, Instant createdAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new OrderHistory(id, orderNo, fromStatus, toStatus, changedBy, reason, createdAt);
    }

    public boolean isNew() {
        return id == null;
    }

    public Long getId() {
        return id;
    }

    public long getOrderNo() {
        return orderNo;
    }

    public OrderStatus getFromStatus() {
        return fromStatus;
    }

    public OrderStatus getToStatus() {
        return toStatus;
    }

    public long getChangedBy() {
        return changedBy;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
