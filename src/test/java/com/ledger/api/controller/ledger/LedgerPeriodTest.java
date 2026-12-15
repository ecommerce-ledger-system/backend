package com.ledger.api.controller.ledger;

import com.jayway.jsonpath.JsonPath;
import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.usecase.ledger.CloseAccountingPeriodUseCase;
import com.ledger.api.usecase.ledger.PostLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.ReadLedgerUseCase;
import com.ledger.api.usecase.ledger.dto.PeriodAccountBalanceAppResponse;
import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 월 마감과 기간 시산표.
 *
 * <p>마감선은 앞으로만 움직이고 테스트들이 같은 DB 를 쓰므로, 다른 테스트가 쓰지 않는 먼 과거(2001~2002년)만 쓰고
 * 연도 순서대로 실행한다. 다른 테스트 클래스는 지금 시각으로 기록하므로 영향을 받지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LedgerPeriodTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private PostLedgerTransactionUseCase postUseCase;
    @Autowired
    private CloseAccountingPeriodUseCase closeUseCase;
    @Autowired
    private ReadLedgerUseCase readUseCase;

    private LedgerApiSupport api;
    private long member;
    private String memberCode;

    @BeforeEach
    void setUp() throws Exception {
        api = new LedgerApiSupport(mockMvc);
        member = api.join("period-" + UUID.randomUUID() + "@example.com");
        memberCode = String.valueOf(10_000 + member);
    }

    @Test
    @Order(1)
    @DisplayName("월 마감: 기간 잔액 확정, 마감된 기간 기록 거부, 차례로 마감, 거래 없는 달 건너뛰기")
    void closeFlow() throws Exception {
        charge("2001-03-10T10:00:00+09:00", 10_000).andExpect(status().isCreated());
        adjust("2001-03-31T23:00:00+09:00", 1_200, "ACCRUED_EXPENSE").andExpect(status().isCreated());
        adjust("2001-03-31T23:10:00+09:00", 3_000, "ACCRUED_REVENUE").andExpect(status().isCreated());
        // UTC 로는 3월 31일이지만 한국 시간으로 4월이다
        charge("2001-04-01T00:30:00+09:00", 500).andExpect(status().isCreated());

        // 마감 전에도 시산표를 계산해 보여 준다
        Map<String, Map<String, Object>> open = lines(trialBalance("2001-03")
                .andExpect(jsonPath("$.closed").value(false))
                .andExpect(jsonPath("$.closedAt").doesNotExist()));
        assertThat(num(open, memberCode, "closingBalance")).isEqualTo(10_000);
        // 마감 전에는 손익 계정이 그대로 남아 있다
        assertThat(num(open, "4100", "closingBalance")).isEqualTo(3_000);
        assertThat(num(open, "4100", "preClosingBalance")).isEqualTo(3_000);

        // 마감
        Map<String, Map<String, Object>> march = lines(close("2001-03").andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("2001-03"))
                .andExpect(jsonPath("$.startAt").value("2001-02-28T15:00:00Z"))
                .andExpect(jsonPath("$.endAt").value("2001-03-31T15:00:00Z"))
                .andExpect(jsonPath("$.closed").value(true))
                .andExpect(jsonPath("$.closedAt").exists())
                .andExpect(jsonPath("$.netIncome").value(1_800)));
        assertThat(march.keySet()).containsExactlyInAnyOrder("1100", "1150", "2200", "3100", "4100", "5100", memberCode);
        assertThat(num(march, "1100", "periodDebit")).isEqualTo(10_000);
        assertThat(num(march, "1100", "closingBalance")).isEqualTo(10_000);
        assertThat(num(march, memberCode, "openingBalance")).isZero();
        assertThat(num(march, memberCode, "periodCredit")).isEqualTo(10_000);
        assertThat(num(march, memberCode, "closingBalance")).isEqualTo(10_000);
        assertThat(num(march, "5100", "adjustingDebit")).isEqualTo(1_200);
        assertThat(num(march, "5100", "unadjustedClosingBalance")).isZero();
        assertThat(num(march, "2200", "unadjustedClosingBalance")).isZero();
        // 마감 분개: 수익 4100 차변 3,000 / 비용 5100 대변 1,200, 순이익 1,800 은 이익잉여금 3100 대변
        assertThat(num(march, "4100", "preClosingBalance")).isEqualTo(3_000);
        assertThat(num(march, "4100", "closingDebit")).isEqualTo(3_000);
        assertThat(num(march, "4100", "closingBalance")).isZero();
        assertThat(num(march, "5100", "preClosingBalance")).isEqualTo(1_200);
        assertThat(num(march, "5100", "closingCredit")).isEqualTo(1_200);
        assertThat(num(march, "5100", "closingBalance")).isZero();
        assertThat(num(march, "3100", "closingCredit")).isEqualTo(1_800);
        assertThat(num(march, "3100", "preClosingBalance")).isZero();
        assertThat(num(march, "3100", "closingBalance")).isEqualTo(1_800);
        assertThat(num(march, "1100", "closingDebit")).isZero();
        mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "period:2001-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].eventType").value("CLOSING_ENTRY"))
                .andExpect(jsonPath("$.content[0].effectiveAt").value("2001-03-31T14:59:59.999999Z"));

        // 저장된 값을 다시 읽어도 같다
        assertThat(lines(trialBalance("2001-03").andExpect(jsonPath("$.closed").value(true)))).isEqualTo(march);

        // 다시 마감할 수 없고, 마감된 기간으로는 기록할 수 없다 (잔액도 그대로)
        close("2001-03").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("이미 마감")));
        long before = api.memberBalance(member);
        charge("2001-03-15T10:00:00+09:00", 700).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("2001-03 기간은 마감")));
        assertThat(api.memberBalance(member)).isEqualTo(before);

        // 4월: 기초 잔액은 3월 기말 잔액
        Map<String, Map<String, Object>> april = lines(trialBalance("2001-04").andExpect(jsonPath("$.closed").value(false)));
        assertThat(num(april, memberCode, "openingBalance")).isEqualTo(10_000);
        assertThat(num(april, memberCode, "periodCredit")).isEqualTo(500);
        assertThat(num(april, memberCode, "closingBalance")).isEqualTo(10_500);
        // 손익 계정은 0 에서, 이익잉여금은 순이익을 넘겨받아 시작한다
        assertThat(april).doesNotContainKeys("4100", "5100");
        assertThat(num(april, "3100", "openingBalance")).isEqualTo(1_800);
        assertThat(jsonNum(trialBalance("2001-04"), "$.netIncome")).isZero();

        // 4월에 거래가 있으니 6월을 먼저 마감할 수 없다
        close("2001-06").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("2001-04 기간에 마감되지 않은 거래")));
        close("2001-04").andExpect(status().isOk());
        // 손익이 없으면 마감 분개를 기록하지 않는다
        mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "period:2001-04"))
                .andExpect(jsonPath("$.content.length()").value(0));

        // 5월은 거래가 없어 건너뛰고 6월을 마감할 수 있다
        Map<String, Map<String, Object>> june = lines(close("2001-06").andExpect(status().isOk()));
        assertThat(num(june, memberCode, "openingBalance")).isEqualTo(10_500);
        assertThat(num(june, memberCode, "closingBalance")).isEqualTo(10_500);

        // 건너뛴 5월도 마감된 기간이다 (저장된 행은 없다)
        Map<String, Map<String, Object>> may = lines(trialBalance("2001-05")
                .andExpect(jsonPath("$.closed").value(true))
                .andExpect(jsonPath("$.closedAt").doesNotExist()));
        assertThat(num(may, memberCode, "openingBalance")).isEqualTo(10_500);
        assertThat(num(may, memberCode, "closingBalance")).isEqualTo(10_500);
        charge("2001-05-20T10:00:00+09:00", 100).andExpect(status().isConflict());

        // 마감선 이전 기간은 마감할 수 없다
        close("2001-02").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("이미 마감된 기간")));

        mockMvc.perform(get("/api/v1/ledger/periods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].period").value("2001-06"))
                .andExpect(jsonPath("$[1].period").value("2001-04"))
                .andExpect(jsonPath("$[2].period").value("2001-03"));
    }

    @Test
    @Order(2)
    @DisplayName("마감 취소: 최근 기간부터, 마감 분개를 역분개해 손익을 되살리고, 다시 기록·마감할 수 있다")
    void reopenFlow() throws Exception {
        // 마감된 기간: 2001-03, 2001-04, 2001-06 (closeFlow)
        reopen("2001-04").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("2001-06")));
        reopen("2001-05").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("마감되지 않았습니다")));

        reopen("2001-06").andExpect(status().isOk()).andExpect(jsonPath("$.closed").value(false));
        reopen("2001-04").andExpect(status().isOk());
        Map<String, Map<String, Object>> march = lines(reopen("2001-03").andExpect(status().isOk())
                .andExpect(jsonPath("$.closed").value(false))
                .andExpect(jsonPath("$.netIncome").value(1_800)));
        // 마감 분개와 그 역분개가 상쇄돼 손익 계정 잔액이 되살아난다
        assertThat(num(march, "4100", "closingBalance")).isEqualTo(3_000);
        assertThat(num(march, "4100", "preClosingBalance")).isEqualTo(3_000);
        assertThat(num(march, "5100", "closingBalance")).isEqualTo(1_200);
        assertThat(num(march, "3100", "closingBalance")).isZero();
        mockMvc.perform(get("/api/v1/ledger/periods"))
                .andExpect(jsonPath("$[*].period", not(hasItem("2001-03"))));

        // 다시 열렸으니 3월로 기록하고 역분개할 수 있다. 역분개는 정리 분개 몫으로 센다.
        long adjusting = transactionId(adjust("2001-03-20T10:00:00+09:00", 400, "ACCRUED_EXPENSE")
                .andExpect(status().isCreated()));
        reverse(adjusting, "{\"effectiveAt\": \"2001-03-21T10:00:00+09:00\"}").andExpect(status().isCreated());
        // 마감 분개는 API 로 되돌릴 수 없다
        long closingEntry = transactionId(mockMvc.perform(get("/api/v1/ledger/transactions")
                .param("referenceId", "period:2001-03").param("eventType", "CLOSING_ENTRY")), "$.content[0].transactionId");
        reverse(closingEntry, "{}").andExpect(status().isBadRequest());

        // 다시 마감: 마감 분개를 새 차수로 기록한다
        march = lines(close("2001-03").andExpect(status().isOk()).andExpect(jsonPath("$.netIncome").value(1_800)));
        assertThat(num(march, "4100", "closingBalance")).isZero();
        assertThat(num(march, "4100", "preClosingBalance")).isEqualTo(3_000);
        assertThat(num(march, "5100", "closingBalance")).isZero();
        assertThat(num(march, "5100", "preClosingBalance")).isEqualTo(1_200);
        assertThat(num(march, "5100", "adjustingDebit")).isEqualTo(1_600);
        assertThat(num(march, "5100", "adjustingCredit")).isEqualTo(400);
        assertThat(num(march, "5100", "unadjustedClosingBalance")).isZero();
        assertThat(num(march, "3100", "closingBalance")).isEqualTo(1_800);
        assertThat(num(march, "3100", "preClosingBalance")).isZero();
        mockMvc.perform(get("/api/v1/ledger/transactions").param("referenceId", "period:2001-03"))
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].eventType").value("CLOSING_ENTRY"))
                .andExpect(jsonPath("$.content[0].eventId").value("period:2001-03:2"))
                .andExpect(jsonPath("$.content[1].eventType").value("REVERSAL"))
                .andExpect(jsonPath("$.content[2].eventId").value("period:2001-03:1"));

        // 마감된 기간 날짜로는 역분개할 수 없다
        long charged = transactionId(charge("2001-04-10T10:00:00+09:00", 200).andExpect(status().isCreated()));
        close("2001-04").andExpect(status().isOk());
        close("2001-06").andExpect(status().isOk());
        reverse(charged, "{\"effectiveAt\": \"2001-04-20T10:00:00+09:00\"}").andExpect(status().isConflict());
        Map<String, Map<String, Object>> april = lines(trialBalance("2001-04"));
        assertThat(num(april, memberCode, "closingBalance")).isEqualTo(200);
    }

    @Test
    @Order(3)
    @DisplayName("형식이 틀린 기간은 400, 끝나지 않은 기간 마감은 409")
    void invalid() throws Exception {
        close("2001-13").andExpect(status().isBadRequest());
        trialBalance("abc").andExpect(status().isBadRequest());
        close("2999-01").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("아직 끝나지 않았습니다")));
        reopen("2001-13").andExpect(status().isBadRequest());
    }

    @Test
    @Order(4)
    @DisplayName("기록과 마감이 동시에 들어와도 커밋된 기록은 모두 기간 잔액에 들어가고, 마감 뒤에는 기록되지 않는다")
    void concurrentPostAndClose() throws Exception {
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads + 1);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> charges = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    postUseCase.post(new PostLedgerTransactionAppRequest("DEPOSIT_CHARGED",
                            "period-cc:" + UUID.randomUUID(), "member:" + member,
                            Instant.parse("2002-03-15T01:00:00Z"), 1_000, member, null, null));
                    return true;
                } catch (BusinessException e) {
                    return false; // 마감된 기간(409) 또는 잠금 대기 초과(409)
                }
            };
            charges.add(pool.submit(task));
        }
        Future<Boolean> closing = pool.submit(() -> {
            start.await();
            try {
                closeUseCase.close("2002-03");
                return true;
            } catch (BusinessException e) {
                return false; // 잠금 대기 초과면 아래에서 다시 마감한다
            }
        });
        start.countDown();
        long committed = 0;
        for (Future<Boolean> f : charges) {
            committed += f.get() ? 1 : 0;
        }
        if (!closing.get()) {
            closeUseCase.close("2002-03");
        }
        pool.shutdown();

        PeriodTrialBalanceAppResponse march = readUseCase.readPeriodTrialBalance("2002-03");
        long closingBalance = march.accounts().stream()
                .filter(a -> a.accountCode().equals(memberCode))
                .mapToLong(PeriodAccountBalanceAppResponse::closingBalance)
                .findFirst().orElse(0);
        assertThat(closingBalance).isEqualTo(committed * 1_000);
        // 이 회원의 기록은 모두 2002-03 이므로 지금 잔액과 기간 기말 잔액이 같아야 한다
        assertThat(api.memberBalance(member)).isEqualTo(closingBalance);
    }

    private ResultActions charge(String effectiveAt, long amount) throws Exception {
        return api.postTransaction("""
                {"eventType": "DEPOSIT_CHARGED", "eventId": "period:%s", "referenceId": "member:%d",
                 "effectiveAt": "%s", "amount": %d, "memberId": %d}
                """.formatted(UUID.randomUUID(), member, effectiveAt, amount, member));
    }

    private ResultActions adjust(String effectiveAt, long amount, String type) throws Exception {
        return api.postTransaction("""
                {"eventType": "ADJUSTING_ENTRY", "eventId": "period-adj:%s", "referenceId": "adjustment:%s",
                 "effectiveAt": "%s", "amount": %d, "adjustmentType": "%s"}
                """.formatted(UUID.randomUUID(), type, effectiveAt, amount, type));
    }

    private ResultActions close(String period) throws Exception {
        return mockMvc.perform(post("/api/v1/ledger/periods/{period}/close", period));
    }

    private ResultActions reopen(String period) throws Exception {
        return mockMvc.perform(post("/api/v1/ledger/periods/{period}/reopen", period));
    }

    private ResultActions reverse(long transactionId, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/ledger/transactions/{id}/reverse", transactionId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static long transactionId(ResultActions result) throws Exception {
        return transactionId(result, "$.transactionId");
    }

    private static long transactionId(ResultActions result, String path) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    private ResultActions trialBalance(String period) throws Exception {
        return mockMvc.perform(get("/api/v1/ledger/periods/{period}/trial-balance", period));
    }

    private static long jsonNum(ResultActions result, String path) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    /** 계정 코드 → 시산표 한 줄 */
    private static Map<String, Map<String, Object>> lines(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(body, "$.accounts");
        return rows.stream().collect(Collectors.toMap(r -> (String) r.get("accountCode"), r -> r));
    }

    private static long num(Map<String, Map<String, Object>> lines, String code, String field) {
        assertThat(lines).containsKey(code);
        return ((Number) lines.get(code).get(field)).longValue();
    }
}
