package com.ledger.api.order.application;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.application.port.out.OrderHistoryRepositoryPort;
import com.ledger.api.order.application.port.out.OrderRepositoryPort;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderHistory;
import com.ledger.api.order.domain.OrderNotFoundException;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.order.domain.PayMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 도메인 서비스 단위 테스트. 아웃바운드 포트를 인메모리 가짜로 갈아끼워 스프링/DB 없이 돈다.
 */
class OrderServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final long BUYER = 1L;
    private static final long SELLER = 2L;

    private FakeOrderRepository orders;
    private FakeHistoryRepository histories;
    private OrderService service;

    @BeforeEach
    void setUp() {
        orders = new FakeOrderRepository();
        histories = new FakeHistoryRepository();
        service = new OrderService(orders, histories, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("주문을 만들면 번호가 채워지고 생성 이력이 남는다")
    void create() {
        Order order = service.create(BUYER, SELLER, PayMethod.CARD, 10000, 0);

        assertThat(order.getNo()).isNotNull();
        assertThat(order.getCreatedAt()).isEqualTo(NOW);
        assertThat(histories.store).singleElement().satisfies(h -> {
            assertThat(h.getOrderNo()).isEqualTo(order.getNo());
            assertThat(h.getFromStatus()).isNull();
            assertThat(h.getToStatus()).isEqualTo(OrderStatus.CREATED);
            assertThat(h.getChangedBy()).isEqualTo(BUYER);
        });
    }

    @Test
    @DisplayName("상태를 바꾸면 저장되고 변경 이력이 남는다")
    void changeStatus() {
        long no = service.create(BUYER, SELLER, PayMethod.CARD, 10000, 0).getNo();

        OrderStatusChange change = service.changeStatus(no, BUYER, OrderStatus.PAID, "결제");
        Order changed = change.order();

        assertThat(change.from()).isEqualTo(OrderStatus.CREATED);
        assertThat(change.history().getToStatus()).isEqualTo(OrderStatus.PAID);

        assertThat(changed.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(orders.findById(no)).get().extracting(Order::getStatus).isEqualTo(OrderStatus.PAID);
        assertThat(histories.store).hasSize(2).last().satisfies(h -> {
            assertThat(h.getFromStatus()).isEqualTo(OrderStatus.CREATED);
            assertThat(h.getToStatus()).isEqualTo(OrderStatus.PAID);
            assertThat(h.getReason()).isEqualTo("결제");
        });
    }

    @Test
    @DisplayName("없는 주문의 상태를 바꾸면 OrderNotFoundException")
    void changeStatusNotFound() {
        assertThatThrownBy(() -> service.changeStatus(999L, BUYER, OrderStatus.PAID, null))
                .isInstanceOf(OrderNotFoundException.class);
        assertThat(histories.store).isEmpty();
    }

    @Test
    @DisplayName("목록은 최근 주문 순이다")
    void findAll() {
        service.create(BUYER, SELLER, PayMethod.CARD, 1000, 0);
        service.create(BUYER, SELLER, PayMethod.MOBILE, 2000, 0);
        service.create(BUYER, SELLER, PayMethod.BANK_TRANSFER, 3000, 0);

        PageResult<Order> page = service.findAll(new PageQuery(0, 2));

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).extracting(Order::getPayMethod)
                .containsExactly(PayMethod.BANK_TRANSFER, PayMethod.MOBILE);
    }

    // ------------------------------------------------------------------

    static class FakeOrderRepository implements OrderRepositoryPort {

        @Override
        public void deleteAll() {
            store.clear();
        }
        private final Map<Long, Order> store = new LinkedHashMap<>();
        private final AtomicLong sequence = new AtomicLong();

        @Override
        public Order save(Order order) {
            Long no = order.isNew() ? sequence.incrementAndGet() : order.getNo();
            long version = order.isNew() ? 0 : order.getVersion() + 1;
            Order saved = Order.reconstitute(no, order.getBuyerId(), order.getSellerId(), order.getPayMethod(),
                    order.getAmount(), order.getFee(), order.getDepositAmount(), order.getStatus(), version,
                    order.getCreatedAt(), order.getUpdatedAt());
            store.put(no, saved);
            return saved;
        }

        @Override
        public Optional<Order> findById(Long orderNo) {
            return Optional.ofNullable(store.get(orderNo));
        }

        @Override
        public PageResult<Order> findAll(PageQuery q) {
            List<Order> sorted = store.values().stream()
                    .sorted(Comparator.comparing(Order::getNo).reversed()).toList();
            return PageResult.of(sorted.stream().skip((long) q.page() * q.size()).limit(q.size()).toList(),
                    q.page(), q.size(), sorted.size());
        }
    }

    static class FakeHistoryRepository implements OrderHistoryRepositoryPort {

        @Override
        public void deleteAll() {
            store.clear();
        }
        private final List<OrderHistory> store = new ArrayList<>();

        @Override
        public OrderHistory save(OrderHistory h) {
            OrderHistory saved = OrderHistory.reconstitute((long) store.size() + 1, h.getOrderNo(), h.getFromStatus(),
                    h.getToStatus(), h.getChangedBy(), h.getReason(), h.getCreatedAt());
            store.add(saved);
            return saved;
        }

        @Override
        public PageResult<OrderHistory> findAll(PageQuery q) {
            return PageResult.of(store.reversed(), q.page(), q.size(), store.size());
        }
    }
}
