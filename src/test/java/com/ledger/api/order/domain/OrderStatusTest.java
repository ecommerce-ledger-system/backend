package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStatusTest {

    @ParameterizedTest(name = "{0} → {1} 은 {2}")
    @CsvSource({
            "CREATED, PAID, BUYER",
            "CREATED, CANCELLED, BUYER",
            "PAID, PREPARING, SELLER",
            "PAID, CANCELLED, BUYER",
            "PREPARING, SHIPPING, SELLER",
            "PREPARING, CANCELLED, BUYER",
            "SHIPPING, DELIVERED, SELLER",
            "DELIVERED, CONFIRMED, BUYER",
            "DELIVERED, RETURN_REQUESTED, BUYER",
            "RETURN_REQUESTED, RETURNED, SELLER",
    })
    @DisplayName("허용된 전이와 그 주체")
    void allowedTransitions(OrderStatus from, OrderStatus to, OrderActor actor) {
        assertThat(from.actorFor(to)).contains(actor);
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} → {1} 은 불가")
    @CsvSource({
            "CREATED, SHIPPING",
            "PAID, DELIVERED",
            "SHIPPING, CANCELLED",
            "DELIVERED, CANCELLED",
            "CONFIRMED, RETURN_REQUESTED",
            "CANCELLED, PAID",
            "PAID, PAID",
    })
    @DisplayName("허용되지 않은 전이")
    void forbiddenTransitions(OrderStatus from, OrderStatus to) {
        assertThat(from.actorFor(to)).isEmpty();
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "CANCELLED", "RETURNED"})
    @DisplayName("구매확정·취소·반품완료는 마지막 상태다")
    void finalStatuses(OrderStatus status) {
        assertThat(status.isFinal()).isTrue();
    }

    @Test
    @DisplayName("없는 이름은 InvalidInputException")
    void parse() {
        assertThat(OrderStatus.from("PAID")).isEqualTo(OrderStatus.PAID);
        assertThatThrownBy(() -> OrderStatus.from("paid")).isInstanceOf(InvalidInputException.class)
                .hasMessageContaining("status");
        assertThatThrownBy(() -> PayMethod.from("CASH")).isInstanceOf(InvalidInputException.class)
                .hasMessageContaining("payMethod");
    }
}
