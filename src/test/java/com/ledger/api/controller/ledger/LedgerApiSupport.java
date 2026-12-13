package com.ledger.api.controller.ledger;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 원장 API 를 부르는 테스트 도우미. 테스트들이 같은 인메모리 DB 를 쓰므로 잔액은 차이로 확인한다.
 */
public record LedgerApiSupport(MockMvc mockMvc) {

    public long join(String email) throws Exception {
        String body = mockMvc.perform(post("/api/v1/members/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    public ResultActions postTransaction(String json) throws Exception {
        return mockMvc.perform(post("/api/v1/ledger/transactions")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    public ResultActions charge(long memberId, long amount, String requestId) throws Exception {
        return postTransaction("""
                {"eventType": "DEPOSIT_CHARGED", "eventId": "deposit_charge:%s", "referenceId": "member:%d",
                 "effectiveAt": "2026-12-13T10:00:00+09:00", "amount": %d, "memberId": %d}
                """.formatted(requestId, memberId, amount, memberId));
    }

    public void charge(long memberId, long amount) throws Exception {
        charge(memberId, amount, UUID.randomUUID().toString()).andExpect(status().isCreated());
    }

    public long memberBalance(long memberId) throws Exception {
        String body = mockMvc.perform(get("/api/v1/ledger/accounts/members/{id}", memberId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.balance")).longValue();
    }

    /** 시스템 계정 코드 → 잔액 (수정 후 시산표) */
    public Map<String, Long> systemBalances() throws Exception {
        return balances(true);
    }

    public Map<String, Long> balances(boolean adjusted) throws Exception {
        String body = mockMvc.perform(get("/api/v1/ledger/trial-balance").param("adjusted", String.valueOf(adjusted)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(body, "$");
        return rows.stream().collect(java.util.stream.Collectors.toMap(
                r -> (String) r.get("accountCode"), r -> ((Number) r.get("balance")).longValue()));
    }

    public static long diff(Map<String, Long> before, Map<String, Long> after, String code) {
        return after.getOrDefault(code, 0L) - before.getOrDefault(code, 0L);
    }
}
