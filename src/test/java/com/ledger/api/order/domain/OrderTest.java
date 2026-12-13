package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant LATER = Instant.parse("2026-01-02T00:00:00Z");
    private static final long BUYER = 1L;
    private static final long SELLER = 2L;

    private static Order saved(OrderStatus status) {
        return Order.reconstitute(10L, BUYER, SELLER, PayMethod.CARD, 9000, 1000, 0, status, 0L, NOW, NOW);
    }

    @Test
    @DisplayName("새 주문은 CREATED 이고 수수료는 저장 금액(예치금 + 결제 금액)의 10%다")
    void create() {
        Order order = Order.create(BUYER, SELLER, PayMethod.CARD, 7000, 3000, NOW);

        assertThat(order.isNew()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(order.getTotalAmount()).isEqualTo(10000);
        assertThat(order.getFee()).isEqualTo(1000);
        assertThat(order.getAmount()).isEqualTo(9000);
        assertThat(order.getDepositAmount()).isEqualTo(3000);
        assertThat(order.getPaymentAmount()).isEqualTo(7000);
        assertThat(order.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("예치금만으로도 주문할 수 있다")
    void depositOnly() {
        Order order = Order.create(BUYER, SELLER, PayMethod.CARD, 0, 5000, NOW);

        assertThat(order.getPaymentAmount()).isZero();
        assertThat(order.getTotalAmount()).isEqualTo(5000);
    }

    @Test
    @DisplayName("자기 자신에게는 주문할 수 없다")
    void selfOrder() {
        assertThatThrownBy(() -> Order.create(BUYER, BUYER, PayMethod.CARD, 1000, 0, NOW))
                .isInstanceOf(SelfOrderNotAllowedException.class);
    }

    @ParameterizedTest(name = "결제 {0}, 예치금 {1}")
    @CsvSource({"0, 0", "-1, 100", "100, -1", "9223372036854775807, 1"})
    @DisplayName("금액이 음수이거나 합이 1원 미만이면(넘침 포함) 거절한다")
    void invalidAmounts(long payment, long deposit) {
        assertThatThrownBy(() -> Order.create(BUYER, SELLER, PayMethod.CARD, payment, deposit, NOW))
                .isInstanceOf(InvalidOrderAmountException.class)
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    @DisplayName("허용된 주체가 바꾸면 상태와 수정 시각이 바뀌고 이전 상태를 돌려준다")
    void changeStatus() {
        Order order = saved(OrderStatus.CREATED);

        OrderStatus from = order.changeStatus(OrderStatus.PAID, BUYER, LATER);

        assertThat(from).isEqualTo(OrderStatus.CREATED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.getUpdatedAt()).isEqualTo(LATER);
        assertThat(order.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("당사자가 아니면 403 계열 예외")
    void stranger() {
        assertThatThrownBy(() -> saved(OrderStatus.CREATED).changeStatus(OrderStatus.PAID, 99L, LATER))
                .isInstanceOf(OrderAccessDeniedException.class);
    }

    @Test
    @DisplayName("판매자가 결제하려 하면 403 계열 예외")
    void wrongActor() {
        assertThatThrownBy(() -> saved(OrderStatus.CREATED).changeStatus(OrderStatus.PAID, SELLER, LATER))
                .isInstanceOf(OrderAccessDeniedException.class)
                .hasMessageContaining("SELLER");
    }

    @Test
    @DisplayName("갈 수 없는 상태면 409 계열 예외이고 상태는 그대로다")
    void invalidTransition() {
        Order order = saved(OrderStatus.CREATED);

        assertThatThrownBy(() -> order.changeStatus(OrderStatus.SHIPPING, SELLER, LATER))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    @DisplayName("이력 사유는 255자를 넘을 수 없다")
    void reasonTooLong() {
        Order order = saved(OrderStatus.CREATED);
        order.changeStatus(OrderStatus.CANCELLED, BUYER, LATER);

        assertThatThrownBy(() -> OrderHistory.changed(order, OrderStatus.CREATED, BUYER, "x".repeat(256)))
                .isInstanceOf(InvalidInputException.class);
    }
}
