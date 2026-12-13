package com.ledger.api.order.domain;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import static com.ledger.api.order.domain.OrderActor.BUYER;
import static com.ledger.api.order.domain.OrderActor.SELLER;

/**
 * 주문 상태와 전이 규칙.
 *
 * <pre>
 * CREATED ─→ PAID ─→ PREPARING ─→ SHIPPING ─→ DELIVERED ─→ CONFIRMED
 *    │         │         │                        │
 *    └─────────┴─────────┴──→ CANCELLED           └─→ RETURN_REQUESTED ─→ RETURNED
 * </pre>
 */
public enum OrderStatus {
    CREATED,
    PAID,
    PREPARING,
    SHIPPING,
    DELIVERED,
    CONFIRMED,
    CANCELLED,
    RETURN_REQUESTED,
    RETURNED;

    private static final Map<OrderStatus, Map<OrderStatus, OrderActor>> TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        TRANSITIONS.put(CREATED, Map.of(PAID, BUYER, CANCELLED, BUYER));
        TRANSITIONS.put(PAID, Map.of(PREPARING, SELLER, CANCELLED, BUYER));
        TRANSITIONS.put(PREPARING, Map.of(SHIPPING, SELLER, CANCELLED, BUYER));
        TRANSITIONS.put(SHIPPING, Map.of(DELIVERED, SELLER));
        TRANSITIONS.put(DELIVERED, Map.of(CONFIRMED, BUYER, RETURN_REQUESTED, BUYER));
        TRANSITIONS.put(RETURN_REQUESTED, Map.of(RETURNED, SELLER));
    }

    /** 이름으로 찾는다. 없는 이름이면 {@link com.ledger.api.common.exception.InvalidInputException}. */
    public static OrderStatus from(String name) {
        return Enums.parse(OrderStatus.class, name, "status");
    }

    /** 이 상태에서 {@code to} 로 바꿀 수 있는 주체. 전이할 수 없으면 비어 있다. */
    public Optional<OrderActor> actorFor(OrderStatus to) {
        return Optional.ofNullable(TRANSITIONS.getOrDefault(this, Map.of()).get(to));
    }

    public boolean canTransitionTo(OrderStatus to) {
        return actorFor(to).isPresent();
    }

    /** 더 바꿀 수 있는 상태가 없다. */
    public boolean isFinal() {
        return TRANSITIONS.getOrDefault(this, Map.of()).isEmpty();
    }
}
