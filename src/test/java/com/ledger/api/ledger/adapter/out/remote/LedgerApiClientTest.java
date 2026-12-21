package com.ledger.api.ledger.adapter.out.remote;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.ledger.api.common.exception.ErrorCode;
import com.ledger.api.common.time.OverridableClock;
import com.ledger.api.ledger.domain.LedgerApiException;
import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.RecordedLedgerEvent;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ledger-api HTTP 클라이언트. JDK 내장 HTTP 서버로 ledger-api 를 흉내 낸다.
 */
class LedgerApiClientTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().findAndAddModules().build();
    private final OverridableClock clock = new OverridableClock(Clock.systemUTC());
    private final Map<String, Captured> captured = new ConcurrentHashMap<>();
    private HttpServer server;
    private LedgerApiClient client;

    record Captured(String method, String body, String clockOverride) {
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
        client = clientFor("http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    @DisplayName("이벤트 기록: POST /internal/ledger/events 에 events 로 보내고 거래 id 를 받는다")
    void record() {
        respond("/internal/ledger/events", 200, """
                [{"eventType": "DEPOSIT_RESERVED", "eventId": "order:7", "transactionId": 42, "created": true}]
                """);

        List<RecordedLedgerEvent> recorded = client.record(List.of(LedgerEvent.of(LedgerEventType.DEPOSIT_RESERVED,
                "order:7", "order:7", Instant.parse("2026-12-01T00:00:00Z"), 3_000).withBuyer(5)));

        assertThat(recorded).containsExactly(new RecordedLedgerEvent("DEPOSIT_RESERVED", "order:7", 42, true));
        Captured request = captured.get("/internal/ledger/events");
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.body())
                .contains("\"events\"", "\"eventType\":\"DEPOSIT_RESERVED\"", "\"eventId\":\"order:7\"",
                        "\"effectiveAt\":\"2026-12-01T00:00:00Z\"", "\"amount\":3000", "\"buyerId\":5");
        assertThat(request.clockOverride()).isNull();
    }

    @Test
    @DisplayName("ledger-api 의 오류 응답은 같은 분류·메시지로 옮긴다 (409 예치금 부족, 404 없는 거래)")
    void translatesErrors() {
        respond("/internal/ledger/events", 409, """
                {"timestamp": "2026-12-01T00:00:00Z", "status": 409, "error": "Conflict",
                 "message": "예치금 잔액이 부족합니다. (회원 #5, 잔액 0원, 사용 3000원)"}
                """);
        respond("/internal/ledger/transactions/9/compensate", 404, """
                {"status": 404, "error": "Not Found", "message": "원장 거래를 찾을 수 없습니다. id=9"}
                """);

        assertThatThrownBy(() -> client.record(List.of(LedgerEvent.of(LedgerEventType.DEPOSIT_RESERVED, "order:1",
                "order:1", Instant.now(), 3_000).withBuyer(5))))
                .isInstanceOfSatisfying(LedgerApiException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
                    assertThat(e.getMessage()).isEqualTo("예치금 잔액이 부족합니다. (회원 #5, 잔액 0원, 사용 3000원)");
                });
        assertThatThrownBy(() -> client.compensate(9, "보상"))
                .isInstanceOfSatisfying(LedgerApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("연결할 수 없으면 503 (UNAVAILABLE) 이다")
    void unavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        LedgerApiClient down = clientFor("http://localhost:" + closedPort);

        assertThatThrownBy(() -> down.registerMemberAccount(1))
                .isInstanceOfSatisfying(LedgerApiException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAVAILABLE);
                    assertThat(e.getMessage()).contains("ledger-api");
                });
    }

    @Test
    @DisplayName("현재 시각을 과거로 바꿔 둔 스레드(데모 데이터)에서는 X-Clock-Override 헤더로 그 시각을 보낸다")
    void clockOverride() {
        respond("/internal/ledger/member-accounts/3", 204, "");

        clock.at(Instant.parse("2026-11-05T01:02:03Z"), () -> {
            client.registerMemberAccount(3);
            return null;
        });

        Captured request = captured.get("/internal/ledger/member-accounts/3");
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.clockOverride()).isEqualTo("2026-11-05T01:02:03Z");
    }

    @Test
    @DisplayName("데모 데이터용 조회·초기화: 거래 수, 마감 기간 수, 원장 초기화")
    void demoHelpers() {
        respond("/api/v1/ledger/transactions", 200, """
                {"content": [], "page": 0, "size": 1, "totalElements": 123, "totalPages": 123}
                """);
        respond("/api/v1/ledger/periods", 200, "[{\"period\": \"2026-11\"}]");
        respond("/internal/ledger/data", 204, "");

        assertThat(client.countTransactions()).isEqualTo(123);
        assertThat(client.countClosedPeriods()).isEqualTo(1);
        client.reset();
        assertThat(captured.get("/internal/ledger/data").method()).isEqualTo("DELETE");
    }

    private LedgerApiClient clientFor(String baseUrl) {
        return new LedgerApiClient(RestClient.builder(), objectMapper, clock, baseUrl,
                Duration.ofMillis(500), Duration.ofSeconds(2));
    }

    private void respond(String path, int status, String body) {
        server.createContext(path, exchange -> {
            captured.put(path, new Captured(exchange.getRequestMethod(),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                    exchange.getRequestHeaders().getFirst("X-Clock-Override")));
            send(exchange, status, body);
        });
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length);
        if (status != 204) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
