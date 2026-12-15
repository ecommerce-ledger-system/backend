package com.ledger.api.controller.demo;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 데모 데이터 생성·초기화.
 *
 * <p>테스트들이 같은 DB 를 쓰므로 앞뒤로 초기화한다. 이 클래스가 끝나면 DB 는 비어 있다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoDataControllerTest {

    private static final String URL = "/api/v1/admin/demo-data";

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    @AfterEach
    void reset() throws Exception {
        mockMvc.perform(delete(URL)).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("생성: 지난달부터 지금까지 데이터가 생기고, 지난달을 마감할 수 있으며, 데이터가 있으면 다시 만들 수 없다")
    void generate() throws Exception {
        mockMvc.perform(post(URL))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.members").value(10))
                .andExpect(jsonPath("$.orders").value(greaterThan(20)))
                .andExpect(jsonPath("$.ledgerTransactions").value(greaterThan(50)))
                .andExpect(jsonPath("$.failures").value(0));

        String orders = body(get("/api/v1/admin/orders?size=100"));
        List<String> statuses = JsonPath.read(orders, "$.content[*].status");
        assertThat(statuses).contains("CONFIRMED", "CANCELLED");
        List<String> methods = JsonPath.read(orders, "$.content[*].payMethod");
        assertThat(methods).contains("CARD", "BANK_TRANSFER", "MOBILE");

        String transactions = body(get("/api/v1/ledger/transactions?size=100"));
        List<String> eventTypes = JsonPath.read(transactions, "$.content[*].eventType");
        assertThat(eventTypes).contains("DEPOSIT_CHARGED", "PURCHASE_CONFIRMED", "CREDIT_CARD_SETTLEMENT_RECEIVED");
        // 결제완료 직후 정산 입금이 기록되므로 미수금은 남지 않는다
        String accounts = body(get("/api/v1/ledger/trial-balance"));
        for (String code : List.of("1111", "1120", "1130")) {
            List<Integer> balance = JsonPath.read(accounts, "$[?(@.accountCode == '" + code + "')].balance");
            assertThat(balance).containsExactly(0);
        }
        // 중복 충전의 역분개 (지난달 초)
        String reversals = body(get("/api/v1/ledger/transactions?eventType=REVERSAL"));
        assertThat((Integer) JsonPath.read(reversals, "$.totalElements")).isPositive();

        mockMvc.perform(post(URL))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("이미 데이터가 있어")));

        YearMonth previous = YearMonth.now(ZoneId.of("Asia/Seoul")).minusMonths(1);
        mockMvc.perform(post("/api/v1/ledger/periods/" + previous + "/close"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closed").value(true));
    }

    @Test
    @DisplayName("초기화: 회원·주문·원장 거래·마감 기간이 모두 지워지고 시스템 계정 잔액이 0 이 되며, 다시 만들 수 있다")
    void deleteAll() throws Exception {
        mockMvc.perform(post(URL)).andExpect(status().isCreated());
        YearMonth previous = YearMonth.now(ZoneId.of("Asia/Seoul")).minusMonths(1);
        mockMvc.perform(post("/api/v1/ledger/periods/" + previous + "/close")).andExpect(status().isOk());

        mockMvc.perform(delete(URL)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/members")).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/admin/orders")).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/admin/orders/histories")).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/ledger/transactions")).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/ledger/periods")).andExpect(jsonPath("$.length()").value(0));

        List<Map<String, Object>> accounts = JsonPath.read(body(get("/api/v1/ledger/trial-balance")), "$[*]");
        assertThat(accounts).isNotEmpty()
                .allSatisfy(a -> assertThat(((Number) a.get("balance")).longValue()).isZero())
                .noneSatisfy(a -> assertThat(a.get("ownerType")).isEqualTo("MEMBER"));

        mockMvc.perform(post(URL)).andExpect(status().isCreated()).andExpect(jsonPath("$.failures").value(0));
    }

    private String body(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
