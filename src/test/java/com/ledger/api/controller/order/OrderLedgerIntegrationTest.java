package com.ledger.api.controller.order;

import com.jayway.jsonpath.JsonPath;
import com.ledger.api.controller.ledger.LedgerApiSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.ledger.api.controller.ledger.LedgerApiSupport.diff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 주문 상태 변경이 원장에 같은 트랜잭션으로 기록되는지, 주문 흐름 끝의 잔액으로 확인한다.
 * 다른 테스트와 DB 를 같이 쓰므로 시스템 계정은 전후 차이로 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderLedgerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private LedgerApiSupport api;
    private long buyer;
    private long seller;

    @BeforeEach
    void setUp() throws Exception {
        api = new LedgerApiSupport(mockMvc);
        buyer = api.join("buyer-" + UUID.randomUUID() + "@example.com");
        seller = api.join("seller-" + UUID.randomUUID() + "@example.com");
    }

    private long order(String payMethod, long totalAmount, long depositAmount) throws Exception {
        String body = mockMvc.perform(post("/api/v1/orders").header("X-Member-Id", buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId": %d, "payMethod": "%s", "totalAmount": %d, "depositAmount": %d}
                                """.formatted(seller, payMethod, totalAmount, depositAmount)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.orderNo")).longValue();
    }

    private ResultActions change(long memberId, long orderNo, String status) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/{no}/status", orderNo).header("X-Member-Id", memberId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private List<String> eventsOf(long orderNo) throws Exception {
        String body = mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "order:" + orderNo))
                .andReturn().getResponse().getContentAsString();
        List<String> events = JsonPath.read(body, "$.content[*].eventType");
        return events.reversed();
    }

    @Test
    @DisplayName("카드+예치금 주문: 예약 → 결제완료(바로 PG 정산 입금) → 구매확정이면 판매자 예치금과 수수료 수익이 생기고 보관금은 비워진다")
    void cardWithDepositToConfirmed() throws Exception {
        api.charge(buyer, 10_000);
        Map<String, Long> before = api.systemBalances();

        long no = order("CARD", 7_000, 3_000);
        assertThat(api.memberBalance(buyer)).isEqualTo(7_000);
        assertThat(diff(before, api.systemBalances(), "2110")).isEqualTo(3_000);

        change(buyer, no, "PAID").andExpect(status().isOk());
        Map<String, Long> paid = api.systemBalances();
        // 결제완료 직후 PG 정산 입금: 카드 매출채권은 남지 않고, 수수료 2.2%(154원)를 뗀 금액이 보통예금에 들어온다
        assertThat(diff(before, paid, "1111")).isZero();
        assertThat(diff(before, paid, "1100")).isEqualTo(6_846);
        assertThat(diff(before, paid, "5100")).isEqualTo(154);
        assertThat(diff(before, paid, "2110")).isZero();
        assertThat(diff(before, paid, "2100")).isEqualTo(10_000);

        for (String s : List.of("PREPARING", "SHIPPING", "DELIVERED")) {
            change(seller, no, s).andExpect(status().isOk());
        }
        change(buyer, no, "CONFIRMED").andExpect(status().isOk());

        Map<String, Long> confirmed = api.systemBalances();
        assertThat(diff(before, confirmed, "2100")).isZero();
        assertThat(diff(before, confirmed, "4100")).isEqualTo(1_000);
        assertThat(api.memberBalance(seller)).isEqualTo(9_000);
        assertThat(api.memberBalance(buyer)).isEqualTo(7_000);
        assertThat(eventsOf(no)).containsExactly("DEPOSIT_RESERVED", "CREDIT_CARD_PAYMENT_COMPLETED",
                "CREDIT_CARD_SETTLEMENT_RECEIVED", "DEPOSIT_PAYMENT_COMPLETED", "PURCHASE_CONFIRMED");
    }

    @Test
    @DisplayName("결제 전 취소: 예약한 예치금을 돌려준다")
    void cancelBeforePayment() throws Exception {
        api.charge(buyer, 5_000);
        Map<String, Long> before = api.systemBalances();
        long no = order("MOBILE", 1_000, 2_000);
        assertThat(api.memberBalance(buyer)).isEqualTo(3_000);

        change(buyer, no, "CANCELLED").andExpect(status().isOk());

        assertThat(api.memberBalance(buyer)).isEqualTo(5_000);
        assertThat(diff(before, api.systemBalances(), "2110")).isZero();
        assertThat(eventsOf(no)).containsExactly("DEPOSIT_RESERVED", "DEPOSIT_RESERVATION_RELEASED");
    }

    @Test
    @DisplayName("계좌이체 결제 후 취소: 결제 금액과 예치금을 모두 구매자 예치금으로 돌려준다. 정산 입금은 그대로다")
    void bankTransferCancelAfterPayment() throws Exception {
        api.charge(buyer, 1_000);
        Map<String, Long> before = api.systemBalances();
        long no = order("BANK_TRANSFER", 5_000, 1_000);
        change(buyer, no, "PAID").andExpect(status().isOk());
        change(seller, no, "PREPARING").andExpect(status().isOk());

        change(buyer, no, "CANCELLED").andExpect(status().isOk());

        Map<String, Long> after = api.systemBalances();
        assertThat(api.memberBalance(buyer)).isEqualTo(6_000);
        assertThat(diff(before, after, "2100")).isZero();
        assertThat(diff(before, after, "1120")).isZero();
        assertThat(diff(before, after, "1100")).isEqualTo(4_950);
        assertThat(diff(before, after, "5100")).isEqualTo(50);
        assertThat(eventsOf(no)).containsExactly("DEPOSIT_RESERVED", "BANK_TRANSFER_PAYMENT_COMPLETED",
                "BANK_TRANSFER_SETTLEMENT_RECEIVED", "DEPOSIT_PAYMENT_COMPLETED", "BANK_TRANSFER_PAYMENT_CANCELLED",
                "DEPOSIT_PAYMENT_CANCELLED");
    }

    @Test
    @DisplayName("카드 결제 후 취소: 카드 매출채권을 역분개하고 PG 가 정산 입금액과 수수료를 돌려받는다")
    void cardCancelAfterPayment() throws Exception {
        Map<String, Long> before = api.systemBalances();
        long no = order("CARD", 4_000, 0);
        change(buyer, no, "PAID").andExpect(status().isOk());
        change(buyer, no, "CANCELLED").andExpect(status().isOk());

        Map<String, Long> after = api.systemBalances();
        assertThat(diff(before, after, "1111")).isZero();
        assertThat(diff(before, after, "2100")).isZero();
        assertThat(diff(before, after, "1100")).isZero();
        assertThat(diff(before, after, "5100")).isZero();
        assertThat(api.memberBalance(buyer)).isZero();
        assertThat(eventsOf(no)).containsExactly("CREDIT_CARD_PAYMENT_COMPLETED", "CREDIT_CARD_SETTLEMENT_RECEIVED",
                "CREDIT_CARD_PAYMENT_CANCELLED", "CREDIT_CARD_SETTLEMENT_CANCELLED");
    }

    @Test
    @DisplayName("원장 기록이 없는 상태 변경(상품준비·배송 등)은 원장에 아무것도 남기지 않는다")
    void noLedgerForShippingSteps() throws Exception {
        long no = order("CARD", 1_000, 0);
        change(buyer, no, "PAID").andExpect(status().isOk());
        change(seller, no, "PREPARING").andExpect(status().isOk());
        change(seller, no, "SHIPPING").andExpect(status().isOk());

        assertThat(eventsOf(no)).containsExactly("CREDIT_CARD_PAYMENT_COMPLETED", "CREDIT_CARD_SETTLEMENT_RECEIVED");
    }
}
