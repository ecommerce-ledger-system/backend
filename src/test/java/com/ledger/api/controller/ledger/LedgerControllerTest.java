package com.ledger.api.controller.ledger;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.ledger.api.controller.ledger.LedgerApiSupport.diff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LedgerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private LedgerApiSupport api;
    private long member;

    @BeforeEach
    void setUp() throws Exception {
        api = new LedgerApiSupport(mockMvc);
        member = api.join("ledger-" + UUID.randomUUID() + "@example.com");
    }

    @Test
    @DisplayName("가입하면 0원 회원 예치금 계정이 생긴다")
    void memberAccountOnJoin() throws Exception {
        mockMvc.perform(get("/api/v1/ledger/accounts/members/{id}", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountCode").value(String.valueOf(10_000 + member)))
                .andExpect(jsonPath("$.accountType").value("LIABILITY"))
                .andExpect(jsonPath("$.normalBalance").value("CREDIT"))
                .andExpect(jsonPath("$.ownerType").value("MEMBER"))
                .andExpect(jsonPath("$.ownerId").value(member))
                .andExpect(jsonPath("$.balance").value(0));
        mockMvc.perform(get("/api/v1/ledger/accounts/members/{id}", 987_654_321L))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("충전하면 201, 보통예금 차변 / 회원 예치금 대변, 잔액이 늘어난다")
    void charge() throws Exception {
        Map<String, Long> before = api.systemBalances();

        api.charge(member, 10_000, "c1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("DEPOSIT_CHARGED"))
                .andExpect(jsonPath("$.referenceId").value("member:" + member))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].accountCode").value("1100"))
                .andExpect(jsonPath("$.entries[0].accountName").value("보통예금"))
                .andExpect(jsonPath("$.entries[0].direction").value("DEBIT"))
                .andExpect(jsonPath("$.entries[1].accountCode").value(String.valueOf(10_000 + member)))
                .andExpect(jsonPath("$.entries[1].direction").value("CREDIT"));

        assertThat(api.memberBalance(member)).isEqualTo(10_000);
        assertThat(diff(before, api.systemBalances(), "1100")).isEqualTo(10_000);
    }

    @Test
    @DisplayName("같은 eventId 로 다시 보내면 200 으로 같은 거래를 돌려주고 한 번만 기록된다")
    void idempotent() throws Exception {
        String first = api.charge(member, 5_000, "same-" + member).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = api.charge(member, 5_000, "same-" + member).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat((Integer) JsonPath.read(second, "$.transactionId"))
                .isEqualTo((Integer) JsonPath.read(first, "$.transactionId"));
        assertThat(api.memberBalance(member)).isEqualTo(5_000);
    }

    @Test
    @DisplayName("주문 이벤트는 API 로 기록할 수 없고, 없는 이벤트·회원·값은 400")
    void rejected() throws Exception {
        api.postTransaction("""
                {"eventType": "DEPOSIT_RESERVED", "eventId": "x", "referenceId": "order:1",
                 "effectiveAt": "2026-12-13T10:00:00Z", "amount": 100, "memberId": %d}
                """.formatted(member))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("DEPOSIT_CHARGED, ADJUSTING_ENTRY")));
        api.postTransaction("""
                {"eventType": "REFUND", "eventId": "x", "referenceId": "r", "effectiveAt": "2026-12-13T10:00:00Z", "amount": 100}
                """).andExpect(status().isBadRequest());
        api.charge(987_654_321L, 100, "nobody").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("회원을 찾을 수 없습니다")));
        api.postTransaction("""
                {"eventType": "DEPOSIT_CHARGED", "eventId": "x", "referenceId": "r", "effectiveAt": "2026-12-13T10:00:00Z", "amount": 100}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("memberId")));
        api.postTransaction("""
                {"eventType": "DEPOSIT_CHARGED", "eventId": "", "referenceId": "r", "amount": 0, "memberId": 1}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.eventId").exists())
                .andExpect(jsonPath("$.fieldErrors.effectiveAt").exists())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());
    }

    @Test
    @DisplayName("결산 정리 분개는 수정 후 시산표에만 들어가고, 전체 차변 합 = 대변 합이다")
    void adjustingAndTrialBalance() throws Exception {
        Map<String, Long> adjustedBefore = api.balances(true);
        Map<String, Long> unadjustedBefore = api.balances(false);

        api.postTransaction("""
                {"eventType": "ADJUSTING_ENTRY", "eventId": "adjustment:%s", "referenceId": "adjustment:ACCRUED_EXPENSE",
                 "effectiveAt": "2026-12-31T23:59:59+09:00", "amount": 1200, "adjustmentType": "ACCRUED_EXPENSE",
                 "memo": "  12월 PG 수수료  "}
                """.formatted(UUID.randomUUID()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memo").value("12월 PG 수수료"))
                .andExpect(jsonPath("$.entries[0].accountCode").value("5100"))
                .andExpect(jsonPath("$.entries[1].accountCode").value("2200"));

        assertThat(diff(adjustedBefore, api.balances(true), "5100")).isEqualTo(1_200);
        assertThat(diff(adjustedBefore, api.balances(true), "2200")).isEqualTo(1_200);
        assertThat(diff(unadjustedBefore, api.balances(false), "5100")).isZero();

        String body = mockMvc.perform(get("/api/v1/ledger/trial-balance")).andReturn().getResponse().getContentAsString();
        List<Number> debits = JsonPath.read(body, "$[*].debitTotal");
        List<Number> credits = JsonPath.read(body, "$[*].creditTotal");
        assertThat(debits.stream().mapToLong(Number::longValue).sum())
                .isEqualTo(credits.stream().mapToLong(Number::longValue).sum());
        List<String> codes = JsonPath.read(body, "$[*].accountCode");
        assertThat(codes).startsWith("1100", "1111", "1119").contains(String.valueOf(10_000 + member));

        mockMvc.perform(get("/api/v1/ledger/transactions").param("eventType", "ADJUSTING_ENTRY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].eventType", everyItem(is("ADJUSTING_ENTRY"))));
        mockMvc.perform(get("/api/v1/ledger/transactions").param("eventType", "NOPE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("계정 단건과 계정별 원장은 최신 분개부터, 없는 계정은 404")
    void accountLedger() throws Exception {
        api.charge(member, 1_000);
        api.charge(member, 2_000);
        String account = mockMvc.perform(get("/api/v1/ledger/accounts/members/{id}", member))
                .andReturn().getResponse().getContentAsString();
        long accountId = ((Number) JsonPath.read(account, "$.accountId")).longValue();

        mockMvc.perform(get("/api/v1/ledger/accounts/{id}", accountId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(3_000))
                .andExpect(jsonPath("$.creditTotal").value(3_000));
        mockMvc.perform(get("/api/v1/ledger/accounts/{id}/entries", accountId).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].amount").value(2_000))
                .andExpect(jsonPath("$.content[0].eventType").value("DEPOSIT_CHARGED"))
                .andExpect(jsonPath("$.content[0].referenceId").value("member:" + member))
                .andExpect(jsonPath("$.content[0].direction").value("CREDIT"));
        mockMvc.perform(get("/api/v1/ledger/accounts/{id}", 987_654_321L)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/ledger/accounts/{id}/entries", 987_654_321L)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "member:" + member))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].entries[1].amount").value(2_000));
    }
}
