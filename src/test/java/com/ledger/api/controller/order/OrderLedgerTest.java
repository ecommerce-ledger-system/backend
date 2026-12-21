package com.ledger.api.controller.order;

import com.jayway.jsonpath.JsonPath;
import com.ledger.api.common.exception.ErrorCode;
import com.ledger.api.ledger.domain.LedgerApiException;
import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.support.FakeLedgerApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 주문 API → 원장 서비스(ledger-api)로 가는 이벤트. 원장은 {@link FakeLedgerApi} 가 대신한다.
 *
 * <p>어떤 이벤트를 어떤 id·금액으로 보내는지, 원장이 거절하거나 응답하지 않으면 주문도 바뀌지 않는지를 본다.
 * 분개(계정·금액)가 맞는지는 ledger-api 의 테스트가 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderLedgerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FakeLedgerApi ledger;

    private long buyer;
    private long seller;

    @BeforeEach
    void setUp() throws Exception {
        jdbcTemplate.update("DELETE FROM order_histories");
        jdbcTemplate.update("DELETE FROM orders");
        jdbcTemplate.update("DELETE FROM member");
        ledger.clear();
        buyer = join("ol-buyer@example.com");
        seller = join("ol-seller@example.com");
        ledger.charge(buyer, 50_000);
    }

    @Test
    @DisplayName("가입하면 원장에 회원 예치금 계정을 만들고, 원장이 응답하지 않으면 가입도 롤백된다(503)")
    void joinRegistersMemberAccount() throws Exception {
        assertThat(ledger.deposit(seller)).isZero();

        ledger.failNext(FakeLedgerApi::down);
        mockMvc.perform(post("/api/v1/members/join").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ol-down@example.com\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.error").value("Service Unavailable"));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM member WHERE email = 'ol-down@example.com'",
                Integer.class)).isZero();
    }

    @Test
    @DisplayName("예치금을 쓴 주문은 DEPOSIT_RESERVED(order:{번호})를, 결제완료는 결제·PG 정산·예치금 사용을 한 번에 보낸다")
    void createAndPay() throws Exception {
        long no = createOrder("CARD", 7_000, 3_000);
        assertThat(ledger.eventsOf("order:" + no))
                .extracting(e -> e.eventType().name(), LedgerEvent::eventId, LedgerEvent::amount, LedgerEvent::buyerId)
                .containsExactly(tuple("DEPOSIT_RESERVED", "order:" + no, 3_000L, buyer));

        changeStatus(buyer, no, "PAID").andExpect(status().isOk());
        long history = latestHistoryId(no);
        assertThat(ledger.eventsOf("order:" + no).subList(1, 4))
                .extracting(e -> e.eventType().name(), LedgerEvent::eventId, LedgerEvent::amount, LedgerEvent::fee)
                .containsExactly(
                        tuple("CREDIT_CARD_PAYMENT_COMPLETED", "order_history:" + history, 7_000L, null),
                        tuple("CREDIT_CARD_SETTLEMENT_RECEIVED", "order_history:" + history, 7_000L, 154L),
                        tuple("DEPOSIT_PAYMENT_COMPLETED", "order_history:" + history, 3_000L, null));
    }

    @Test
    @DisplayName("결제 후 취소는 결제 취소·정산 회수·예치금 환불을, 구매확정은 판매 대금(수수료 포함)을 보낸다")
    void cancelAndConfirm() throws Exception {
        long cancelled = createOrder("MOBILE", 10_000, 0);
        changeStatus(buyer, cancelled, "PAID");
        changeStatus(buyer, cancelled, "CANCELLED").andExpect(status().isOk());
        assertThat(ledger.eventsOf("order:" + cancelled)).extracting(e -> e.eventType().name())
                .containsExactly("MOBILE_PAYMENT_COMPLETED", "MOBILE_SETTLEMENT_RECEIVED",
                        "MOBILE_PAYMENT_CANCELLED", "MOBILE_SETTLEMENT_CANCELLED");

        long confirmed = createOrder("CARD", 20_000, 0);
        for (String[] step : new String[][]{{"PAID", "b"}, {"PREPARING", "s"}, {"SHIPPING", "s"}, {"DELIVERED", "s"},
                {"CONFIRMED", "b"}}) {
            changeStatus(step[1].equals("b") ? buyer : seller, confirmed, step[0]).andExpect(status().isOk());
        }
        LedgerEvent purchase = ledger.eventsOf("order:" + confirmed).getLast();
        assertThat(purchase.eventType().name()).isEqualTo("PURCHASE_CONFIRMED");
        assertThat(purchase.amount()).isEqualTo(20_000);
        assertThat(purchase.sellerId()).isEqualTo(seller);
        assertThat(purchase.fee()).isEqualTo(2_000);
        assertThat(ledger.deposit(seller)).isEqualTo(18_000);
    }

    @Test
    @DisplayName("원장이 거절하면(마감된 기간 409) 같은 상태·메시지로 응답하고 주문 상태와 이력은 그대로다")
    void ledgerRejectionRollsBackOrder() throws Exception {
        long no = createOrder("CARD", 5_000, 0);
        ledger.failNext(() -> new LedgerApiException(ErrorCode.CONFLICT,
                "마감된 기간에는 기록할 수 없습니다. (2026-11 마감)"));

        changeStatus(buyer, no, "PAID")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(containsString("마감된 기간")));

        assertThat(orderStatus(no)).isEqualTo("CREATED");
        assertThat(historyCount(no)).isEqualTo(1);
        assertThat(ledger.eventsOf("order:" + no)).isEmpty();
    }

    @Test
    @DisplayName("원장에 연결할 수 없으면 503 이고 주문은 만들어지지 않는다")
    void ledgerDownRejectsOrder() throws Exception {
        ledger.failNext(FakeLedgerApi::down);

        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 1000, "depositAmount": 1000}
                """.formatted(seller))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("ledger-api")));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM orders", Integer.class)).isZero();
        assertThat(ledger.deposit(buyer)).isEqualTo(50_000);
    }

    private long createOrder(String payMethod, long payment, long deposit) throws Exception {
        String body = createOrder(buyer, """
                {"sellerId": %d, "payMethod": "%s", "totalAmount": %d, "depositAmount": %d}
                """.formatted(seller, payMethod, payment, deposit))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.orderNo")).longValue();
    }

    private ResultActions createOrder(long memberId, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/orders").header(OrderController.MEMBER_ID_HEADER, memberId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions changeStatus(long memberId, long orderNo, String status) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/{orderNo}/status", orderNo)
                .header(OrderController.MEMBER_ID_HEADER, memberId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\",\"reason\":null}"));
    }

    private long join(String email) throws Exception {
        String body = mockMvc.perform(post("/api/v1/members/join").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String orderStatus(long no) {
        return jdbcTemplate.queryForObject("SELECT status FROM orders WHERE no = ?", String.class, no);
    }

    private int historyCount(long no) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM order_histories WHERE order_no = ?", Integer.class, no);
    }

    private long latestHistoryId(long no) {
        return jdbcTemplate.queryForObject("SELECT max(id) FROM order_histories WHERE order_no = ?", Long.class, no);
    }
}
