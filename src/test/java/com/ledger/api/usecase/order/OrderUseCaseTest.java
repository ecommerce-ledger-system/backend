package com.ledger.api.usecase.order;

import com.ledger.api.common.exception.InvalidInputException;
import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.order.application.OrderService;
import com.ledger.api.order.application.OrderStatusChange;
import com.ledger.api.order.domain.OrderHistory;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.order.domain.PayMethod;
import com.ledger.api.order.domain.SellerNotFoundException;
import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import com.ledger.api.usecase.order.impl.ChangeOrderStatusUseCaseImpl;
import com.ledger.api.usecase.order.impl.CreateOrderUseCaseImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 유스케이스 구현체가 도메인 서비스들을 조율하고 AppResponse로 변환하는지 확인한다.
 */
class OrderUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private MemberService memberService;
    private OrderService orderService;
    private LedgerService ledgerService;

    @BeforeEach
    void setUp() {
        memberService = mock(MemberService.class);
        orderService = mock(OrderService.class);
        ledgerService = mock(LedgerService.class);
    }

    private static Order sample(OrderStatus status) {
        return Order.reconstitute(10L, 1L, 2L, PayMethod.CARD, 9000, 1000, 3000, status, 0L, NOW, NOW);
    }

    @Test
    @DisplayName("판매자가 회원이면 주문을 만들고, 예치금을 예약하고, 금액을 모두 내보낸다")
    void create() {
        when(memberService.exists(2L)).thenReturn(true);
        when(orderService.create(1L, 2L, PayMethod.CARD, 7000, 3000)).thenReturn(sample(OrderStatus.CREATED));

        OrderAppResponse response = new CreateOrderUseCaseImpl(memberService, orderService, ledgerService)
                .create(new CreateOrderAppRequest(1L, 2L, "CARD", 7000, 3000));

        assertThat(response.no()).isEqualTo(10L);
        assertThat(response.payMethod()).isEqualTo("CARD");
        assertThat(response.totalAmount()).isEqualTo(10000);
        assertThat(response.paymentAmount()).isEqualTo(7000);
        assertThat(response.status()).isEqualTo("CREATED");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LedgerEvent>> recorded = ArgumentCaptor.forClass(List.class);
        verify(ledgerService).record(recorded.capture());
        assertThat(recorded.getValue()).singleElement().satisfies(event -> {
            assertThat(event.eventType()).isEqualTo(LedgerEventType.DEPOSIT_RESERVED);
            assertThat(event.eventId()).isEqualTo("order:10");
            assertThat(event.amount()).isEqualTo(3000);
            assertThat(event.buyerId()).isEqualTo(1L);
        });
    }

    @Test
    @DisplayName("판매자가 회원이 아니면 주문을 만들지 않는다")
    void sellerNotFound() {
        when(memberService.exists(2L)).thenReturn(false);

        assertThatThrownBy(() -> new CreateOrderUseCaseImpl(memberService, orderService, ledgerService)
                .create(new CreateOrderAppRequest(1L, 2L, "CARD", 7000, 0)))
                .isInstanceOf(SellerNotFoundException.class);
        verifyNoInteractions(orderService, ledgerService);
    }

    @Test
    @DisplayName("없는 결제수단 이름이면 회원 확인도 하지 않는다")
    void unknownPayMethod() {
        assertThatThrownBy(() -> new CreateOrderUseCaseImpl(memberService, orderService, ledgerService)
                .create(new CreateOrderAppRequest(1L, 2L, "CASH", 7000, 0)))
                .isInstanceOf(InvalidInputException.class);
        verify(memberService, never()).exists(anyLong());
    }

    @Test
    @DisplayName("상태 이름을 해석해 도메인 서비스에 넘기고, 결제완료와 PG 정산 입금을 원장에 기록한다")
    void changeStatus() {
        OrderHistory history = OrderHistory.reconstitute(5L, 10L, OrderStatus.CREATED, OrderStatus.PAID, 1L, "결제", NOW);
        when(orderService.changeStatus(10L, 1L, OrderStatus.PAID, "결제"))
                .thenReturn(new OrderStatusChange(sample(OrderStatus.PAID), OrderStatus.CREATED, history));

        OrderAppResponse response = new ChangeOrderStatusUseCaseImpl(orderService, ledgerService)
                .changeStatus(new ChangeOrderStatusAppRequest(10L, 1L, "PAID", "결제"));

        assertThat(response.status()).isEqualTo("PAID");
        // 세 이벤트를 원장의 한 트랜잭션으로 함께 기록한다
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LedgerEvent>> recorded = ArgumentCaptor.forClass(List.class);
        verify(ledgerService, times(1)).record(recorded.capture());
        assertThat(recorded.getValue())
                .extracting(LedgerEvent::eventType, LedgerEvent::amount, LedgerEvent::fee, LedgerEvent::eventId)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(LedgerEventType.CREDIT_CARD_PAYMENT_COMPLETED, 7000L, null, "order_history:5"),
                        // 결제완료 직후 PG 정산 입금 (카드 수수료 2.2%)
                        org.assertj.core.groups.Tuple.tuple(LedgerEventType.CREDIT_CARD_SETTLEMENT_RECEIVED, 7000L, 154L, "order_history:5"),
                        org.assertj.core.groups.Tuple.tuple(LedgerEventType.DEPOSIT_PAYMENT_COMPLETED, 3000L, null, "order_history:5"));
    }
}
