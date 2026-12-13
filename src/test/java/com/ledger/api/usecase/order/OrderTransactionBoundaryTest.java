package com.ledger.api.usecase.order;

import com.ledger.api.order.application.OrderService;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderConcurrentModificationException;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.order.domain.PayMethod;
import com.ledger.api.order.domain.SelfOrderNotAllowedException;
import com.ledger.api.order.domain.SellerNotFoundException;
import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 주문과 변경 이력이 한 트랜잭션으로 묶이는지, 동시 변경을 막는지 검증한다.
 */
@SpringBootTest
class OrderTransactionBoundaryTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private CreateOrderUseCase createOrderUseCase;

    @Autowired
    private ChangeOrderStatusUseCase changeOrderStatusUseCase;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long buyerId;
    private long sellerId;

    @BeforeEach
    void resetStore() {
        jdbcTemplate.update("DELETE FROM order_histories");
        jdbcTemplate.update("DELETE FROM orders");
        jdbcTemplate.update("DELETE FROM member");
        buyerId = insertMember("buyer@example.com");
        sellerId = insertMember("seller@example.com");
    }

    private long insertMember(String email) {
        jdbcTemplate.update("INSERT INTO member (email, created_at, updated_at) VALUES (?, now(), now())", email);
        return jdbcTemplate.queryForObject("SELECT id FROM member WHERE email = ?", Long.class, email);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private long createOrder() {
        return createOrderUseCase.create(new CreateOrderAppRequest(buyerId, sellerId, "CARD", 10000, 0)).no();
    }

    @Test
    @DisplayName("트랜잭션 없이 도메인 서비스를 직접 부르면 예외가 난다")
    void domainServiceRequiresCallerTransaction() {
        assertThatThrownBy(() -> orderService.create(buyerId, sellerId, PayMethod.CARD, 1000, 0))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(count("orders")).isZero();
    }

    @Test
    @DisplayName("주문을 만들면 주문과 생성 이력이 함께 남는다")
    void createWritesOrderAndHistory() {
        createOrder();

        assertThat(count("orders")).isEqualTo(1);
        assertThat(count("order_histories")).isEqualTo(1);
    }

    @Test
    @DisplayName("없는 판매자나 자기 주문은 아무것도 남기지 않는다")
    void rejectedCreateLeavesNothing() {
        assertThatThrownBy(() -> createOrderUseCase.create(new CreateOrderAppRequest(buyerId, 9999L, "CARD", 1000, 0)))
                .isInstanceOf(SellerNotFoundException.class);
        assertThatThrownBy(() -> createOrderUseCase.create(new CreateOrderAppRequest(buyerId, buyerId, "CARD", 1000, 0)))
                .isInstanceOf(SelfOrderNotAllowedException.class);

        assertThat(count("orders")).isZero();
        assertThat(count("order_histories")).isZero();
    }

    @Test
    @DisplayName("상태 변경 뒤 같은 경계에서 실패하면 주문 상태와 이력이 함께 롤백된다")
    void changeStatusRollsBackTogether() {
        long no = createOrder();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> tx.execute(status -> {
            orderService.changeStatus(no, buyerId, OrderStatus.PAID, null);
            throw new IllegalStateException("의도적 실패");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(jdbcTemplate.queryForObject("SELECT status FROM orders WHERE no = ?", String.class, no))
                .isEqualTo("CREATED");
        assertThat(count("order_histories")).isEqualTo(1);
    }

    @Test
    @DisplayName("읽은 뒤 다른 트랜잭션이 먼저 바꾸면 늦은 쪽은 충돌로 실패하고 아무것도 남기지 않는다")
    void concurrentChangeConflicts() {
        long no = createOrder();
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate inner = new TransactionTemplate(transactionManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> outer.execute(status -> {
            Order read = orderService.findById(no); // 늦은 쪽이 먼저 읽는다
            assertThat(read.getStatus()).isEqualTo(OrderStatus.CREATED);
            inner.execute(s -> orderService.changeStatus(no, buyerId, OrderStatus.CANCELLED, "먼저"));
            return orderService.changeStatus(no, buyerId, OrderStatus.PAID, "나중");
        })).isInstanceOf(OrderConcurrentModificationException.class);

        assertThat(jdbcTemplate.queryForObject("SELECT status FROM orders WHERE no = ?", String.class, no))
                .isEqualTo("CANCELLED");
        assertThat(count("order_histories")).isEqualTo(2);
    }

    @Test
    @DisplayName("유스케이스로 상태를 바꾸면 버전이 오른다")
    void versionIncreases() {
        long no = createOrder();

        changeOrderStatusUseCase.changeStatus(new ChangeOrderStatusAppRequest(no, buyerId, "PAID", null));

        assertThat(jdbcTemplate.queryForObject("SELECT version FROM orders WHERE no = ?", Long.class, no))
                .isEqualTo(1L);
    }
}
