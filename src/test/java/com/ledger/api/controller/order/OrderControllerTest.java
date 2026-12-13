package com.ledger.api.controller.order;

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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 컨트롤러 → 유스케이스 → 도메인 서비스 → 영속성 어댑터 → H2 전 구간 통합 테스트.
 * dashboard 가 부르는 네 엔드포인트를 그 요청·응답 모양 그대로 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    private static final String MEMBER_ID = OrderController.MEMBER_ID_HEADER;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long buyer;
    private long seller;
    private long stranger;

    @BeforeEach
    void resetStore() throws Exception {
        jdbcTemplate.update("DELETE FROM order_histories");
        jdbcTemplate.update("DELETE FROM orders");
        jdbcTemplate.update("DELETE FROM member");
        buyer = join("buyer@example.com");
        seller = join("seller@example.com");
        stranger = join("stranger@example.com");
    }

    private long join(String email) throws Exception {
        String body = mockMvc.perform(post("/api/v1/members/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("\\D", ""));
    }

    private ResultActions createOrder(Long memberId, String body) throws Exception {
        var request = post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(body);
        if (memberId != null) {
            request.header(MEMBER_ID, memberId);
        }
        return mockMvc.perform(request);
    }

    private long createOrder(long sellerId, long totalAmount, long depositAmount) throws Exception {
        String body = createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": %d, "depositAmount": %d}
                """.formatted(sellerId, totalAmount, depositAmount))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"orderNo\":(\\d+).*", "$1"));
    }

    /** 회원 예치금 충전 (원장 API) */
    private void charge(long memberId, long amount) throws Exception {
        mockMvc.perform(post("/api/v1/ledger/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventType": "DEPOSIT_CHARGED", "eventId": "charge:%d:%d", "referenceId": "member:%d",
                                 "effectiveAt": "2026-12-13T10:00:00+09:00", "amount": %d, "memberId": %d}
                                """.formatted(memberId, System.nanoTime(), memberId, amount, memberId)))
                .andExpect(status().isCreated());
    }

    private ResultActions changeStatus(long memberId, long orderNo, String status) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/{orderNo}/status", orderNo)
                .header(MEMBER_ID, memberId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\",\"reason\":\"test\"}"));
    }

    // ------------------------------------------------------------------
    // POST /api/v1/orders
    // ------------------------------------------------------------------

    @Test
    @DisplayName("주문하면 201과 금액 내역을 돌려준다")
    void create() throws Exception {
        charge(buyer, 3000);
        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 7000, "depositAmount": 3000}
                """.formatted(seller))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNo").isNumber())
                .andExpect(jsonPath("$.totalAmount").value(10000))
                .andExpect(jsonPath("$.amount").value(9000))
                .andExpect(jsonPath("$.fee").value(1000))
                .andExpect(jsonPath("$.depositAmount").value(3000))
                .andExpect(jsonPath("$.paymentAmount").value(7000));
    }

    @Test
    @DisplayName("예치금이 모자라면 409 이고 주문도 만들어지지 않는다")
    void insufficientDeposit() throws Exception {
        charge(buyer, 2999);

        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 7000, "depositAmount": 3000}
                """.formatted(seller))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("예치금 잔액이 부족합니다")));

        mockMvc.perform(get("/api/v1/admin/orders"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/ledger/accounts/members/{memberId}", buyer))
                .andExpect(jsonPath("$.balance").value(2999));
    }

    @Test
    @DisplayName("depositAmount 를 빼면 0으로 본다")
    void depositDefaultsToZero() throws Exception {
        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "MOBILE", "totalAmount": 10000}
                """.formatted(seller))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.depositAmount").value(0))
                .andExpect(jsonPath("$.paymentAmount").value(10000));
    }

    @Test
    @DisplayName("X-Member-Id 가 없으면 400")
    void missingMemberHeader() throws Exception {
        createOrder(null, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 1000}
                """.formatted(seller))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("X-Member-Id")));
    }

    @Test
    @DisplayName("필수 값이 없거나 음수면 400과 fieldErrors")
    void validation() throws Exception {
        createOrder(buyer, "{\"totalAmount\": -1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.sellerId").exists())
                .andExpect(jsonPath("$.fieldErrors.payMethod").exists())
                .andExpect(jsonPath("$.fieldErrors.totalAmount").exists());
    }

    @Test
    @DisplayName("없는 결제수단이면 400")
    void unknownPayMethod() throws Exception {
        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CASH", "totalAmount": 1000}
                """.formatted(seller))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("payMethod")));
    }

    @Test
    @DisplayName("금액 합이 0원이면 400")
    void zeroTotal() throws Exception {
        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 0, "depositAmount": 0}
                """.formatted(seller))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("자기 자신에게 주문하면 400")
    void selfOrder() throws Exception {
        createOrder(buyer, """
                {"sellerId": %d, "payMethod": "CARD", "totalAmount": 1000}
                """.formatted(buyer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("자기 자신에게 주문할 수 없습니다."));
    }

    @Test
    @DisplayName("없는 판매자면 400")
    void sellerNotFound() throws Exception {
        createOrder(buyer, """
                {"sellerId": 99999, "payMethod": "CARD", "totalAmount": 1000}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("판매자")));
    }

    // ------------------------------------------------------------------
    // POST /api/v1/orders/{orderNo}/status
    // ------------------------------------------------------------------

    @Test
    @DisplayName("구매자 결제 → 판매자 준비·배송·배송완료 → 구매자 구매확정")
    void happyPath() throws Exception {
        long no = createOrder(seller, 10000, 0);

        changeStatus(buyer, no, "PAID").andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNo").value(no))
                .andExpect(jsonPath("$.status").value("PAID"));
        changeStatus(seller, no, "PREPARING").andExpect(status().isOk());
        changeStatus(seller, no, "SHIPPING").andExpect(status().isOk());
        changeStatus(seller, no, "DELIVERED").andExpect(status().isOk());
        changeStatus(buyer, no, "CONFIRMED").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("판매자가 결제하려 하면 403")
    void wrongActor() throws Exception {
        long no = createOrder(seller, 10000, 0);

        changeStatus(seller, no, "PAID").andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("주문 당사자가 아니면 403")
    void stranger() throws Exception {
        long no = createOrder(seller, 10000, 0);

        changeStatus(stranger, no, "PAID").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    @DisplayName("갈 수 없는 상태면 409")
    void invalidTransition() throws Exception {
        long no = createOrder(seller, 10000, 0);
        changeStatus(buyer, no, "CANCELLED").andExpect(status().isOk());

        changeStatus(buyer, no, "PAID").andExpect(status().isConflict());
    }

    @Test
    @DisplayName("없는 주문이면 404, 없는 상태 이름이면 400")
    void notFoundAndUnknownStatus() throws Exception {
        changeStatus(buyer, 99999, "PAID").andExpect(status().isNotFound());

        long no = createOrder(seller, 10000, 0);
        changeStatus(buyer, no, "SHIPPED").andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------
    // GET /api/v1/admin/orders, /api/v1/admin/orders/histories
    // ------------------------------------------------------------------

    @Test
    @DisplayName("관리자 주문 목록은 최근 주문 순이고 dashboard 가 쓰는 필드를 모두 담는다")
    void adminOrders() throws Exception {
        charge(buyer, 3000);
        long first = createOrder(seller, 1000, 0);
        long second = createOrder(seller, 7000, 3000);

        mockMvc.perform(get("/api/v1/admin/orders").param("page", "0").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content[0].no").value(second))
                .andExpect(jsonPath("$.content[1].no").value(first))
                .andExpect(jsonPath("$.content[0].buyerId").value(buyer))
                .andExpect(jsonPath("$.content[0].sellerId").value(seller))
                .andExpect(jsonPath("$.content[0].payMethod").value("CARD"))
                .andExpect(jsonPath("$.content[0].amount").value(9000))
                .andExpect(jsonPath("$.content[0].fee").value(1000))
                .andExpect(jsonPath("$.content[0].totalAmount").value(10000))
                .andExpect(jsonPath("$.content[0].depositAmount").value(3000))
                .andExpect(jsonPath("$.content[0].paymentAmount").value(7000))
                .andExpect(jsonPath("$.content[0].status").value("CREATED"))
                .andExpect(jsonPath("$.content[0].createdAt").isString())
                .andExpect(jsonPath("$.content[0].updatedAt").isString());
    }

    @Test
    @DisplayName("관리자 이력 목록은 최신 순이고 생성 이력의 fromStatus 는 null 이다")
    void adminHistories() throws Exception {
        long no = createOrder(seller, 1000, 0);
        changeStatus(buyer, no, "PAID").andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/orders/histories").param("page", "0").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].orderNo").value(no))
                .andExpect(jsonPath("$.content[0].fromStatus").value("CREATED"))
                .andExpect(jsonPath("$.content[0].toStatus").value("PAID"))
                .andExpect(jsonPath("$.content[0].changedBy").value(buyer))
                .andExpect(jsonPath("$.content[0].reason").value("test"))
                .andExpect(jsonPath("$.content[0].createdAt").isString())
                .andExpect(jsonPath("$.content[1].fromStatus").value(nullValue()))
                .andExpect(jsonPath("$.content[1].toStatus").value("CREATED"))
                .andExpect(jsonPath("$.content[1].changedBy").value(buyer));
    }

    @Test
    @DisplayName("size 가 100을 넘으면 400")
    void sizeOutOfRange() throws Exception {
        mockMvc.perform(get("/api/v1/admin/orders").param("size", "101"))
                .andExpect(status().isBadRequest());
    }
}
