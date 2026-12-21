package com.ledger.api.ledger.adapter.out.remote;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.ledger.api.common.exception.ErrorCode;
import com.ledger.api.common.time.OverridableClock;
import com.ledger.api.ledger.application.port.out.LedgerApiPort;
import com.ledger.api.ledger.domain.LedgerApiException;
import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.RecordedLedgerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 원장 서비스(ledger-api) HTTP 클라이언트. gateway 를 거치지 않고 ledger-api 를 직접 부른다.
 *
 * <ul>
 *   <li>ledger-api 의 오류 응답({status, error, message})은 같은 분류·메시지의 {@link LedgerApiException} 으로 바꾼다.</li>
 *   <li>연결 실패·시간 초과는 503 이다. 쓰기 요청이라 여기서 다시 보내지 않는다 (보상과 멱등 키가 정합성을 맡는다).</li>
 *   <li>데모 데이터를 만드는 중(현재 시각을 과거로 바꿔 둔 스레드)이면 X-Clock-Override 헤더로 그 시각을 보낸다.</li>
 * </ul>
 */
@Component
class LedgerApiClient implements LedgerApiPort {

    private static final Logger log = LoggerFactory.getLogger(LedgerApiClient.class);
    static final String CLOCK_OVERRIDE_HEADER = "X-Clock-Override";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    LedgerApiClient(RestClient.Builder builder, ObjectMapper objectMapper, OverridableClock clock,
                    @Value("${app.ledger-api.base-url}") String baseUrl,
                    @Value("${app.ledger-api.connect-timeout:PT1S}") Duration connectTimeout,
                    @Value("${app.ledger-api.read-timeout:PT5S}") Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        // 시각은 ISO-8601 문자열로 보내고, ledger-api 응답에 모르는 필드가 있어도 읽는다
        ObjectMapper json = objectMapper.copy()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.objectMapper = json;
        this.restClient = builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .messageConverters(converters -> {
                    converters.removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
                    converters.add(new MappingJackson2HttpMessageConverter(json));
                })
                .requestInterceptor((request, body, execution) -> {
                    clock.overridden().ifPresent(instant ->
                            request.getHeaders().set(CLOCK_OVERRIDE_HEADER, instant.toString()));
                    return execution.execute(request, body);
                })
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    throw toException(response);
                })
                .build();
        log.info("ledger-api client: baseUrl={}, connectTimeout={}, readTimeout={}", baseUrl, connectTimeout, readTimeout);
    }

    @Override
    public List<RecordedLedgerEvent> record(List<LedgerEvent> events) {
        List<EventBody> body = events.stream().map(EventBody::from).toList();
        return call(() -> restClient.post().uri("/internal/ledger/events")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("events", body))
                .retrieve()
                .body(new ParameterizedTypeReference<List<RecordedLedgerEvent>>() {
                }));
    }

    @Override
    public void compensate(long transactionId, String memo) {
        call(() -> restClient.post().uri("/internal/ledger/transactions/{id}/compensate", transactionId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ReverseBody(null, memo))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public void registerMemberAccount(long memberId) {
        call(() -> restClient.put().uri("/internal/ledger/member-accounts/{id}", memberId)
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public long chargeDeposit(long memberId, String eventId, String referenceId, Instant effectiveAt, long amount,
                              String memo) {
        TransactionBody created = call(() -> restClient.post().uri("/api/v1/ledger/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ChargeBody("DEPOSIT_CHARGED", eventId, referenceId, effectiveAt, amount, memberId, memo))
                .retrieve()
                .body(TransactionBody.class));
        return created.transactionId();
    }

    @Override
    public void reverse(long transactionId, Instant effectiveAt, String memo) {
        call(() -> restClient.post().uri("/api/v1/ledger/transactions/{id}/reverse", transactionId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ReverseBody(effectiveAt, memo))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public long countTransactions() {
        PageBody page = call(() -> restClient.get().uri("/api/v1/ledger/transactions?page=0&size=1")
                .retrieve()
                .body(PageBody.class));
        return page.totalElements();
    }

    @Override
    public int countClosedPeriods() {
        List<?> periods = call(() -> restClient.get().uri("/api/v1/ledger/periods")
                .retrieve()
                .body(List.class));
        return periods == null ? 0 : periods.size();
    }

    @Override
    public void reset() {
        call(() -> restClient.delete().uri("/internal/ledger/data")
                .retrieve()
                .toBodilessEntity());
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (ResourceAccessException e) {
            throw LedgerApiException.unavailable(e);
        }
    }

    /** ledger-api 의 오류 응답을 같은 분류와 메시지로 옮긴다. */
    private LedgerApiException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        ErrorBody error = readError(response);
        ErrorCode code = switch (status) {
            case 400 -> ErrorCode.INVALID_INPUT;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 409 -> ErrorCode.CONFLICT;
            case 502, 503, 504 -> ErrorCode.UNAVAILABLE;
            default -> status >= 500 ? ErrorCode.INTERNAL_ERROR : ErrorCode.INVALID_INPUT;
        };
        String message = error != null && error.message() != null ? error.message()
                : "원장 서비스(ledger-api)가 요청을 처리하지 못했습니다. (" + status + ")";
        if (status >= 500) {
            log.error("ledger-api error: status={}, message={}", status, message);
        }
        return new LedgerApiException(code, message);
    }

    private ErrorBody readError(ClientHttpResponse response) {
        try {
            byte[] bytes = response.getBody().readAllBytes();
            return bytes.length == 0 ? null : objectMapper.readValue(bytes, ErrorBody.class);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- ledger-api 요청·응답 본문

    record EventBody(String eventType, String eventId, String referenceId, Instant effectiveAt, long amount,
                     Long fee, Long sellerId, Long buyerId) {
        static EventBody from(LedgerEvent e) {
            return new EventBody(e.eventType().name(), e.eventId(), e.referenceId(), e.effectiveAt(), e.amount(),
                    e.fee(), e.sellerId(), e.buyerId());
        }
    }

    record ChargeBody(String eventType, String eventId, String referenceId, Instant effectiveAt, long amount,
                      Long memberId, String memo) {
    }

    record ReverseBody(Instant effectiveAt, String memo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TransactionBody(long transactionId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PageBody(long totalElements) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorBody(Integer status, String error, String message, Map<String, String> fieldErrors) {
    }
}
