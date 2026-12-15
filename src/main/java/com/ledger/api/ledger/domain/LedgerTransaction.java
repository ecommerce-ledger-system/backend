package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * 원장 거래 (분개 묶음). 한 번 기록하면 바꾸지 않는다.
 * 같은 (eventType, eventId) 는 한 번만 기록된다 (재시도 안전).
 */
public class LedgerTransaction {

    public static final int MAX_KEY_LENGTH = 100;
    public static final int MAX_MEMO_LENGTH = 200;

    private final Long id;
    private final LedgerEventType eventType;
    private final String eventId;
    private final String referenceId;
    /** 업무상 발생 시각 */
    private final Instant effectiveAt;
    /** 원장에 기록한 시각 */
    private final Instant recordedAt;
    private final String memo;
    /** 역분개면 원 거래 id, 아니면 null */
    private final Long reversalOf;
    private final List<LedgerEntry> entries;

    private LedgerTransaction(Long id, LedgerEventType eventType, String eventId, String referenceId,
                              Instant effectiveAt, Instant recordedAt, String memo, Long reversalOf,
                              List<LedgerEntry> entries) {
        this.id = id;
        this.eventType = Objects.requireNonNull(eventType, "eventType은 필수입니다.");
        this.eventId = requireKey(eventId, "eventId");
        this.referenceId = requireKey(referenceId, "referenceId");
        this.effectiveAt = Objects.requireNonNull(effectiveAt, "effectiveAt은 필수입니다.");
        this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt은 필수입니다.");
        if (memo != null && memo.length() > MAX_MEMO_LENGTH) {
            throw new InvalidLedgerRequestException("memo 는 " + MAX_MEMO_LENGTH + "자를 넘을 수 없습니다.");
        }
        this.memo = memo;
        if ((eventType == LedgerEventType.REVERSAL) != (reversalOf != null)) {
            throw new IllegalArgumentException("역분개만 원 거래 id 를 갖는다: eventType=" + eventType);
        }
        this.reversalOf = reversalOf;
        this.entries = List.copyOf(entries);
    }

    /**
     * 분개 규칙대로 새 거래를 만든다. 계정은 {@code accountIdOf} 로 계정 id 를 찾는다.
     *
     * @throws InvalidLedgerRequestException 이벤트에 맞지 않는 입력
     */
    public static LedgerTransaction record(LedgerEventType eventType, String eventId, String referenceId,
                                           Instant effectiveAt, String memo, PostingInput input,
                                           Function<AccountRef, Long> accountIdOf, Instant now) {
        List<Posting> postings = postingsOf(eventType, input);
        List<LedgerEntry> entries = new ArrayList<>();
        for (Posting posting : postings) {
            entries.add(LedgerEntry.create(accountIdOf.apply(posting.account()), posting.direction(), posting.amount(), now));
        }
        return new LedgerTransaction(null, eventType, eventId, referenceId, effectiveAt, now, memo, null, entries);
    }

    /**
     * 이 거래의 역분개: 같은 계정·금액에 차변·대변만 바꾼 새 거래. eventId 는 원 거래 id, referenceId 는 원 거래와 같다.
     *
     * @throws InvalidLedgerRequestException 역분개를 다시 역분개하려는 경우
     */
    public LedgerTransaction reversal(Instant effectiveAt, String memo, Instant now) {
        if (id == null) {
            throw new IllegalStateException("저장된 거래만 역분개할 수 있습니다.");
        }
        if (eventType == LedgerEventType.REVERSAL) {
            throw new InvalidLedgerRequestException("역분개는 다시 역분개할 수 없습니다. transactionId=" + id);
        }
        List<LedgerEntry> reversed = entries.stream()
                .map(e -> LedgerEntry.create(e.getAccountId(), e.getDirection().opposite(), e.getAmount(), now))
                .toList();
        return new LedgerTransaction(null, LedgerEventType.REVERSAL, String.valueOf(id), referenceId, effectiveAt, now,
                memo, id, reversed);
    }

    /**
     * 입력을 검사하고 분개 규칙을 적용한다. 차변 합 = 대변 합이 아니면 규칙 오류다.
     *
     * @throws InvalidLedgerRequestException 이벤트에 맞지 않는 입력
     */
    public static List<Posting> postingsOf(LedgerEventType eventType, PostingInput input) {
        if (input.amount() <= 0) {
            throw new InvalidLedgerRequestException("amount 는 0보다 커야 합니다.");
        }
        String invalid = eventType.validate(input);
        if (invalid != null) {
            throw new InvalidLedgerRequestException(invalid);
        }
        List<Posting> postings = eventType.postings(input);
        long debit = postings.stream().filter(p -> p.direction() == Direction.DEBIT).mapToLong(Posting::amount).sum();
        long credit = postings.stream().filter(p -> p.direction() == Direction.CREDIT).mapToLong(Posting::amount).sum();
        if (debit != credit) {
            throw new IllegalStateException("분개 불균형: debit=" + debit + ", credit=" + credit + " (" + eventType + ")");
        }
        return postings;
    }

    public static LedgerTransaction reconstitute(Long id, LedgerEventType eventType, String eventId, String referenceId,
                                                 Instant effectiveAt, Instant recordedAt, String memo,
                                                 Long reversalOf, List<LedgerEntry> entries) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new LedgerTransaction(id, eventType, eventId, referenceId, effectiveAt, recordedAt, memo, reversalOf,
                entries);
    }

    /**
     * 계정별로 합친 전기 금액. account id 오름차순이다:
     * 동시에 전기하는 거래들이 같은 순서로 잔액을 잠가야 교착 상태가 생기지 않는다.
     */
    public List<BalanceDelta> balanceDeltas() {
        Map<Long, long[]> sums = new TreeMap<>();
        for (LedgerEntry entry : entries) {
            long[] sum = sums.computeIfAbsent(entry.getAccountId(), id -> new long[2]);
            sum[entry.getDirection() == Direction.DEBIT ? 0 : 1] += entry.getAmount();
        }
        return sums.entrySet().stream()
                .map(e -> new BalanceDelta(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();
    }

    private static String requireKey(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new InvalidLedgerRequestException(field + " 는 필수입니다.");
        }
        if (value.length() > MAX_KEY_LENGTH) {
            throw new InvalidLedgerRequestException(field + " 는 " + MAX_KEY_LENGTH + "자를 넘을 수 없습니다.");
        }
        return value;
    }

    public boolean isNew() {
        return id == null;
    }

    public Long getId() {
        return id;
    }

    public LedgerEventType getEventType() {
        return eventType;
    }

    public String getEventId() {
        return eventId;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public Instant getEffectiveAt() {
        return effectiveAt;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public String getMemo() {
        return memo;
    }

    public Long getReversalOf() {
        return reversalOf;
    }

    public List<LedgerEntry> getEntries() {
        return entries;
    }

    /** 한 거래가 한 계정에 더하는 차변·대변 금액 */
    public record BalanceDelta(long accountId, long debit, long credit) {
    }
}
