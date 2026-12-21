package com.ledger.api.controller.demo;

import com.ledger.api.support.FakeLedgerApi;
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
import java.util.List;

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
 * 원장은 {@link FakeLedgerApi} 가 대신한다 (원장 쪽 분개·시산표는 ledger-api 의 테스트가 본다).
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoDataControllerTest {

    private static final String URL = "/api/v1/admin/demo-data";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FakeLedgerApi ledger;

    @BeforeEach
    @AfterEach
    void reset() throws Exception {
        ledger.clear();
        mockMvc.perform(delete(URL)).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("생성: 지난달부터 지금까지 회원·주문이 생기고 원장 기록을 원장 서비스에 보내며, 데이터가 있으면 다시 만들 수 없다")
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

        assertThat(ledger.events()).extracting(e -> e.eventType().name())
                .contains("DEPOSIT_RESERVED", "PURCHASE_CONFIRMED", "CREDIT_CARD_SETTLEMENT_RECEIVED");
        // 중복 충전의 역분개 (지난달 초)
        assertThat(ledger.reversed()).hasSize(1);
        // 회원마다 예치금 계정을 만들었다
        List<Integer> memberIds = JsonPath.read(body(get("/api/v1/members?size=100")), "$.content[*].id");
        assertThat(memberIds).allSatisfy(id -> assertThat(ledger.deposit(id)).isNotNull());

        mockMvc.perform(post(URL))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("이미 데이터가 있어")));
    }

    @Test
    @DisplayName("초기화: 회원·주문·이력이 지워지고 원장 서비스도 초기화되며, 다시 만들 수 있다")
    void deleteAll() throws Exception {
        mockMvc.perform(post(URL)).andExpect(status().isCreated());

        mockMvc.perform(delete(URL)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/members")).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/admin/orders")).andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/admin/orders/histories")).andExpect(jsonPath("$.totalElements").value(0));
        assertThat(ledger.countTransactions()).isZero();

        mockMvc.perform(post(URL)).andExpect(status().isCreated()).andExpect(jsonPath("$.failures").value(0));
    }

    @Test
    @DisplayName("초기화 중 원장 서비스에 연결할 수 없으면 503 이고 회원·주문도 지우지 않는다")
    void deleteAllRollsBackWhenLedgerIsDown() throws Exception {
        mockMvc.perform(post(URL)).andExpect(status().isCreated());
        ledger.failNext(FakeLedgerApi::down);

        mockMvc.perform(delete(URL))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Service Unavailable"))
                .andExpect(jsonPath("$.message").value(containsString("ledger-api")));

        mockMvc.perform(get("/api/v1/members")).andExpect(jsonPath("$.totalElements").value(10));
    }

    private String body(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
