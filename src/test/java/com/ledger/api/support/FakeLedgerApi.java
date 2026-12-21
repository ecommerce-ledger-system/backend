package com.ledger.api.support;

import com.ledger.api.common.exception.ErrorCode;
import com.ledger.api.ledger.application.port.out.LedgerApiPort;
import com.ledger.api.ledger.domain.LedgerApiException;
import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.RecordedLedgerEvent;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * 테스트용 원장 서비스. ledger-api 대신 메모리에서 같은 약속을 지킨다.
 *
 * <ul>
 *   <li>(eventType, eventId) 멱등: 같은 이벤트는 created=false 로 기존 거래 id 를 돌려준다</li>
 *   <li>한 번에 보낸 이벤트는 전부 기록되거나 하나도 기록되지 않는다</li>
 *   <li>회원 예치금: 예약·사용·취소·구매확정만 따라간다. 모자라면 ledger-api 와 같은 409 메시지</li>
 *   <li>{@link #failNext} 로 다음 호출을 실패시킨다 (원장 거절·다운 흉내)</li>
 * </ul>
 * 분개 규칙(계정·금액)은 ledger-api 가 검증하므로 여기서는 보지 않는다.
 */
@Primary
@Component
public class FakeLedgerApi implements LedgerApiPort {

    public record Recorded(long transactionId, LedgerEvent event) {
    }

    public record Compensation(long transactionId, String memo) {
    }

    private final AtomicLong ids = new AtomicLong();
    private final Map<String, Recorded> byEvent = new LinkedHashMap<>();
    private final Map<Long, Long> deposits = new HashMap<>();
    private final List<Compensation> compensations = new ArrayList<>();
    private final List<Long> reversed = new ArrayList<>();
    private Supplier<RuntimeException> nextFailure;
    private int compensationFailures;
    private long manualTransactions;

    /** 테스트마다 처음 상태로 */
    public synchronized void clear() {
        byEvent.clear();
        deposits.clear();
        compensations.clear();
        reversed.clear();
        nextFailure = null;
        compensationFailures = 0;
        manualTransactions = 0;
    }

    /** 다음 record/registerMemberAccount/chargeDeposit 호출 하나를 이 예외로 실패시킨다. */
    public synchronized void failNext(Supplier<RuntimeException> failure) {
        this.nextFailure = failure;
    }

    /** 다음 보상 역분개 count 번을 실패시킨다 (ledger-api 다운 흉내). */
    public synchronized void failCompensations(int count) {
        this.compensationFailures = count;
    }

    public static LedgerApiException down() {
        return LedgerApiException.unavailable(new java.io.IOException("Connection refused"));
    }

    public synchronized void charge(long memberId, long amount) {
        deposits.merge(memberId, amount, Long::sum);
    }

    public synchronized Long deposit(long memberId) {
        return deposits.get(memberId);
    }

    public synchronized List<LedgerEvent> events() {
        return byEvent.values().stream().map(Recorded::event).toList();
    }

    public synchronized List<LedgerEvent> eventsOf(String referenceId) {
        return events().stream().filter(e -> e.referenceId().equals(referenceId)).toList();
    }

    public synchronized List<Recorded> recorded() {
        return List.copyOf(byEvent.values());
    }

    /** 공개 역분개 API 로 되돌린 거래 id (데모 데이터의 중복 충전 취소) */
    public synchronized List<Long> reversed() {
        return List.copyOf(reversed);
    }

    public synchronized List<Compensation> compensations() {
        return List.copyOf(compensations);
    }

    // ---------------------------------------------------------------- LedgerApiPort

    @Override
    public synchronized List<RecordedLedgerEvent> record(List<LedgerEvent> events) {
        throwIfFailing();
        Map<Long, Long> after = new HashMap<>(deposits);
        for (LedgerEvent event : events) {
            if (!byEvent.containsKey(key(event))) {
                applyDeposit(after, event);
            }
        }
        deposits.clear();
        deposits.putAll(after);
        List<RecordedLedgerEvent> result = new ArrayList<>();
        for (LedgerEvent event : events) {
            Recorded existing = byEvent.get(key(event));
            if (existing != null) {
                result.add(new RecordedLedgerEvent(event.eventType().name(), event.eventId(), existing.transactionId(), false));
                continue;
            }
            Recorded recorded = new Recorded(ids.incrementAndGet(), event);
            byEvent.put(key(event), recorded);
            result.add(new RecordedLedgerEvent(event.eventType().name(), event.eventId(), recorded.transactionId(), true));
        }
        return result;
    }

    @Override
    public synchronized void compensate(long transactionId, String memo) {
        if (compensationFailures > 0) {
            compensationFailures--;
            throw down();
        }
        if (compensations.stream().noneMatch(c -> c.transactionId() == transactionId)) {
            compensations.add(new Compensation(transactionId, memo));
        }
    }

    @Override
    public synchronized void registerMemberAccount(long memberId) {
        throwIfFailing();
        deposits.putIfAbsent(memberId, 0L);
    }

    @Override
    public synchronized long chargeDeposit(long memberId, String eventId, String referenceId, Instant effectiveAt,
                                           long amount, String memo) {
        throwIfFailing();
        if (!deposits.containsKey(memberId)) {
            throw new LedgerApiException(ErrorCode.INVALID_INPUT, "회원을 찾을 수 없습니다. memberId=" + memberId);
        }
        deposits.merge(memberId, amount, Long::sum);
        manualTransactions++;
        return ids.incrementAndGet();
    }

    @Override
    public synchronized void reverse(long transactionId, Instant effectiveAt, String memo) {
        if (!reversed.contains(transactionId)) {
            reversed.add(transactionId);
            manualTransactions++;
        }
    }

    @Override
    public synchronized long countTransactions() {
        return byEvent.size() + manualTransactions;
    }

    @Override
    public synchronized int countClosedPeriods() {
        return 0;
    }

    @Override
    public synchronized void reset() {
        throwIfFailing();
        clear();
    }

    private void throwIfFailing() {
        if (nextFailure != null) {
            RuntimeException failure = nextFailure.get();
            nextFailure = null;
            throw failure;
        }
    }

    private static String key(LedgerEvent event) {
        return event.eventType() + "|" + event.eventId();
    }

    /** 회원 예치금이 움직이는 이벤트만 따라간다 (ledger-api 분개 규칙 중 회원 예치금 쪽). */
    private static void applyDeposit(Map<Long, Long> deposits, LedgerEvent event) {
        LedgerEventType type = event.eventType();
        switch (type) {
            case DEPOSIT_RESERVED -> {
                long balance = deposits.getOrDefault(event.buyerId(), 0L);
                if (balance < event.amount()) {
                    throw new LedgerApiException(ErrorCode.CONFLICT, "예치금 잔액이 부족합니다. (회원 #" + event.buyerId()
                            + ", 잔액 " + balance + "원, 사용 " + event.amount() + "원)");
                }
                deposits.put(event.buyerId(), balance - event.amount());
            }
            case DEPOSIT_RESERVATION_RELEASED, DEPOSIT_PAYMENT_CANCELLED, BANK_TRANSFER_PAYMENT_CANCELLED ->
                    deposits.merge(event.buyerId(), event.amount(), Long::sum);
            case PURCHASE_CONFIRMED -> deposits.merge(event.sellerId(), event.amount() - event.fee(), Long::sum);
            default -> {
            }
        }
    }
}
