package com.ledger.api.controller.ledger;

import com.jayway.jsonpath.JsonPath;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 역분개 API: 차변·대변을 바꾼 거래로 되돌리기, 한 번만, 되돌릴 수 없는 거래. (지금 시각 기준, 열린 기간) */
@SpringBootTest
@AutoConfigureMockMvc
class LedgerReversalTest {

    @Autowired
    private MockMvc mockMvc;

    private LedgerApiSupport api;
    private long member;

    @BeforeEach
    void setUp() throws Exception {
        api = new LedgerApiSupport(mockMvc);
        member = api.join("reversal-" + UUID.randomUUID() + "@example.com");
    }

    @Test
    @DisplayName("충전을 역분개하면 차변·대변을 바꾼 REVERSAL 거래가 생기고 잔액이 되돌아간다. 두 번째 요청은 200 으로 같은 역분개")
    void reverseCharge() throws Exception {
        long charged = id(api.charge(member, 5_000, UUID.randomUUID().toString()).andExpect(status().isCreated()));
        assertThat(api.memberBalance(member)).isEqualTo(5_000);

        long reversal = id(reverse(charged, """
                {"memo": "중복 충전 취소"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("REVERSAL"))
                .andExpect(jsonPath("$.eventId").value(String.valueOf(charged)))
                .andExpect(jsonPath("$.referenceId").value("member:" + member))
                .andExpect(jsonPath("$.reversalOf").value(charged))
                .andExpect(jsonPath("$.memo").value("중복 충전 취소"))
                .andExpect(jsonPath("$.entries[0].accountCode").value("1100"))
                .andExpect(jsonPath("$.entries[0].direction").value("CREDIT"))
                .andExpect(jsonPath("$.entries[1].accountCode").value(String.valueOf(10_000 + member)))
                .andExpect(jsonPath("$.entries[1].direction").value("DEBIT")));
        assertThat(api.memberBalance(member)).isZero();

        // 다시 보내도 기록하지 않는다 (본문 없이 보내도 된다)
        mockMvc.perform(post("/api/v1/ledger/transactions/{id}/reverse", charged))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value(reversal));
        assertThat(api.memberBalance(member)).isZero();

        // 원 거래와 역분개는 같은 referenceId 로 함께 보인다
        mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "member:" + member))
                .andExpect(jsonPath("$.content[0].eventType").value("REVERSAL"))
                .andExpect(jsonPath("$.content[1].eventType").value("DEPOSIT_CHARGED"))
                .andExpect(jsonPath("$.content[1].reversalOf").doesNotExist());
    }

    @Test
    @DisplayName("결산 정리 분개의 역분개는 수정 전 시산표에서도 정리 분개 몫으로 빠진다")
    void reverseAdjusting() throws Exception {
        Map<String, Long> adjustedBefore = api.balances(true);
        Map<String, Long> unadjustedBefore = api.balances(false);

        long adjusting = id(api.postTransaction("""
                {"eventType": "ADJUSTING_ENTRY", "eventId": "rev-adj:%s", "referenceId": "adjustment:ACCRUED_EXPENSE",
                 "effectiveAt": "2026-12-13T10:00:00+09:00", "amount": 700, "adjustmentType": "ACCRUED_EXPENSE"}
                """.formatted(UUID.randomUUID())).andExpect(status().isCreated()));
        reverse(adjusting, "{}").andExpect(status().isCreated());

        Map<String, Long> adjustedAfter = api.balances(true);
        Map<String, Long> unadjustedAfter = api.balances(false);
        for (String code : List.of("5100", "2200")) {
            assertThat(LedgerApiSupport.diff(adjustedBefore, adjustedAfter, code)).as(code).isZero();
            assertThat(LedgerApiSupport.diff(unadjustedBefore, unadjustedAfter, code)).as(code).isZero();
        }
    }

    @Test
    @DisplayName("PG 정산 입금: 채권이 줄고 수수료를 뺀 만큼 보통예금, 수수료만큼 지급수수료가 는다. 역분개할 수 있다")
    void settlementReceived() throws Exception {
        Map<String, Long> before = api.balances(true);
        String json = """
                {"eventType": "CREDIT_CARD_SETTLEMENT_RECEIVED", "eventId": "settle:%s",
                 "referenceId": "settlement:CARD:2026-12-02", "effectiveAt": "2026-12-02T10:00:00+09:00",
                 "amount": 30000, "fee": 600}
                """.formatted(UUID.randomUUID());
        long settled = id(api.postTransaction(json).andExpect(status().isCreated())
                .andExpect(jsonPath("$.entries.length()").value(3)));

        Map<String, Long> after = api.balances(true);
        assertThat(LedgerApiSupport.diff(before, after, "1100")).isEqualTo(29_400);
        assertThat(LedgerApiSupport.diff(before, after, "5100")).isEqualTo(600);
        assertThat(LedgerApiSupport.diff(before, after, "1111")).isEqualTo(-30_000);

        reverse(settled, "{}").andExpect(status().isCreated());
        assertThat(LedgerApiSupport.diff(before, api.balances(true), "1111")).isZero();

        api.postTransaction("""
                {"eventType": "MOBILE_SETTLEMENT_RECEIVED", "eventId": "settle:%s", "referenceId": "settlement:MOBILE",
                 "effectiveAt": "2026-12-02T10:00:00+09:00", "amount": 1000}
                """.formatted(UUID.randomUUID()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("fee")));
    }

    @Test
    @DisplayName("autoReverse: 결산 정리 분개와 함께 다음 달 1일 00:00(한국 시간)자 역분개를 기록한다. 재요청은 다시 기록하지 않는다")
    void autoReverse() throws Exception {
        String reference = "adjustment:auto-" + UUID.randomUUID();
        String eventId = "auto-adj:" + UUID.randomUUID();
        String json = """
                {"eventType": "ADJUSTING_ENTRY", "eventId": "%s", "referenceId": "%s",
                 "effectiveAt": "2026-12-31T23:00:00+09:00", "amount": 900, "adjustmentType": "ACCRUED_EXPENSE",
                 "autoReverse": true}
                """.formatted(eventId, reference);
        Map<String, Long> before = api.balances(true);

        long adjusting = id(api.postTransaction(json).andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("ADJUSTING_ENTRY")));
        api.postTransaction(json).andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value(adjusting));

        mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", reference))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].eventType").value("REVERSAL"))
                .andExpect(jsonPath("$.content[0].reversalOf").value(adjusting))
                // 한국 시간 2027-01-01 00:00
                .andExpect(jsonPath("$.content[0].effectiveAt").value("2026-12-31T15:00:00Z"))
                .andExpect(jsonPath("$.content[0].memo").value(containsString("자동 역분개")));
        // 지금 잔액(모든 기록 합)에서는 바로 상쇄된다. 기간별로는 12월에 비용, 1월에 비용 차감으로 나뉜다.
        assertThat(LedgerApiSupport.diff(before, api.balances(true), "5100")).isZero();

        api.postTransaction("""
                {"eventType": "DEPOSIT_CHARGED", "eventId": "auto-dep:%s", "referenceId": "member:%d",
                 "effectiveAt": "2026-12-13T10:00:00+09:00", "amount": 100, "memberId": %d, "autoReverse": true}
                """.formatted(UUID.randomUUID(), member, member))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("autoReverse")));
    }

    @Test
    @DisplayName("역분개로 회원 예치금이 0 아래로 내려가면 409, 주문 거래·역분개는 API 로 되돌릴 수 없어 400, 없는 거래는 404")
    void rejected() throws Exception {
        long seller = api.join("reversal-seller-" + UUID.randomUUID() + "@example.com");
        long charged = id(api.charge(member, 1_000, UUID.randomUUID().toString()).andExpect(status().isCreated()));
        // 예치금 1,000 을 모두 쓰는 주문
        String order = mockMvc.perform(post("/api/v1/orders").header("X-Member-Id", member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 2000, "depositAmount": 1000}
                                """.formatted(seller)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long orderNo = ((Number) JsonPath.read(order, "$.orderNo")).longValue();

        reverse(charged, "{}").andExpect(status().isConflict());
        assertThat(api.memberBalance(member)).isZero();

        String body = mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "order:" + orderNo))
                .andReturn().getResponse().getContentAsString();
        long reserved = ((Number) JsonPath.read(body, "$.content[0].transactionId")).longValue();
        reverse(reserved, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("DEPOSIT_RESERVED")));

        long other = id(api.charge(member, 300, UUID.randomUUID().toString()));
        long reversal = id(reverse(other, "{}").andExpect(status().isCreated()));
        reverse(reversal, "{}").andExpect(status().isBadRequest());

        reverse(Long.MAX_VALUE, "{}").andExpect(status().isNotFound());
        reverse(other, """
                {"memo": "%s"}""".formatted("x".repeat(201))).andExpect(status().isBadRequest());
    }

    private ResultActions reverse(long transactionId, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/ledger/transactions/{id}/reverse", transactionId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static long id(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.transactionId")).longValue();
    }
}
