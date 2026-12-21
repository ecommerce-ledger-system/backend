package com.ledger.api.ledger.application;

import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.support.FakeLedgerApi;
import com.ledger.api.usecase.order.ChangeOrderStatusUseCase;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 보상 역분개: 원장에 기록한 뒤 backend 트랜잭션이 롤백되면 그 거래를 원장에서 되돌린다.
 * 원장은 {@link FakeLedgerApi} 가 대신한다.
 */
@SpringBootTest
class LedgerCompensationTest {

    @Autowired
    private FakeLedgerApi ledger;
    @Autowired
    private LedgerService ledgerService;
    @Autowired
    private LedgerCompensator compensator;
    @Autowired
    private CreateOrderUseCase createOrderUseCase;
    @Autowired
    private ChangeOrderStatusUseCase changeOrderStatusUseCase;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private long buyer;
    private long seller;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM ledger_compensation");
        jdbcTemplate.update("DELETE FROM order_histories");
        jdbcTemplate.update("DELETE FROM orders");
        jdbcTemplate.update("DELETE FROM member");
        ledger.clear();
        tx = new TransactionTemplate(transactionManager);
        buyer = insertMember("comp-buyer@example.com");
        seller = insertMember("comp-seller@example.com");
    }

    @Test
    @DisplayName("결제완료를 원장에 기록한 뒤 주문 트랜잭션이 롤백되면, 새로 기록된 거래를 나중 것부터 역분개한다")
    void compensatesOnRollback() {
        long no = createOrderUseCase.create(new CreateOrderAppRequest(buyer, seller, "CARD", 10_000, 0)).no();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            changeOrderStatusUseCase.changeStatus(new ChangeOrderStatusAppRequest(no, buyer, "PAID", null));
            throw new IllegalStateException("커밋 전에 실패 (예: 다른 쓰기의 충돌)");
        })).isInstanceOf(IllegalStateException.class);

        List<Long> recorded = ledger.recorded().stream().map(FakeLedgerApi.Recorded::transactionId).toList();
        assertThat(recorded).hasSize(2); // 카드 결제완료 + PG 정산 입금
        assertThat(ledger.compensations()).extracting(FakeLedgerApi.Compensation::transactionId)
                .containsExactly(recorded.get(1), recorded.get(0));
        assertThat(ledger.compensations().getFirst().memo()).contains("CREDIT_CARD_SETTLEMENT_RECEIVED");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM orders WHERE no = ?", String.class, no))
                .isEqualTo("CREATED");
    }

    @Test
    @DisplayName("커밋되면 보상하지 않는다")
    void noCompensationOnCommit() {
        long no = createOrderUseCase.create(new CreateOrderAppRequest(buyer, seller, "CARD", 10_000, 0)).no();
        changeOrderStatusUseCase.changeStatus(new ChangeOrderStatusAppRequest(no, buyer, "PAID", null));

        assertThat(ledger.recorded()).hasSize(2);
        assertThat(ledger.compensations()).isEmpty();
    }

    @Test
    @DisplayName("이미 원장에 있던 이벤트(created=false)는 이번 요청이 만든 거래가 아니므로 되돌리지 않는다")
    void doesNotCompensateExistingEvents() {
        LedgerEvent existing = event("order_history:1");
        ledger.record(List.of(existing));

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            ledgerService.record(List.of(existing, event("order_history:2")));
            throw new IllegalStateException("롤백");
        })).isInstanceOf(IllegalStateException.class);

        long created = ledger.recorded().get(1).transactionId();
        assertThat(ledger.compensations()).extracting(FakeLedgerApi.Compensation::transactionId)
                .containsExactly(created);
    }

    @Test
    @DisplayName("보상 중 원장에 연결할 수 없으면 남겨 두고, 다시 시도해 끝낸다")
    void retriesFailedCompensation() {
        ledger.failCompensations(1);

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            ledgerService.record(List.of(event("order_history:9")));
            throw new IllegalStateException("롤백");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(ledger.compensations()).isEmpty();
        assertThat(pending()).isEqualTo(1);

        assertThat(compensator.retryPending()).isEqualTo(1);
        assertThat(ledger.compensations()).hasSize(1);
        assertThat(pending()).isZero();
        assertThat(compensator.retryPending()).isZero();
    }

    private int pending() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM ledger_compensation WHERE done_at IS NULL",
                Integer.class);
    }

    private static LedgerEvent event(String eventId) {
        return LedgerEvent.of(LedgerEventType.CREDIT_CARD_PAYMENT_COMPLETED, eventId, "order:1",
                Instant.parse("2026-12-01T00:00:00Z"), 1_000);
    }

    private long insertMember(String email) {
        jdbcTemplate.update("INSERT INTO member (email, created_at, updated_at) VALUES (?, now(), now())", email);
        return jdbcTemplate.queryForObject("SELECT id FROM member WHERE email = ?", Long.class, email);
    }
}
