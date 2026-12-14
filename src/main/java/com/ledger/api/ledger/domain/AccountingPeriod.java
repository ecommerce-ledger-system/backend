package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * 회계 기간. 한국 시간(Asia/Seoul) 기준 한 달이며 [startAt, endAt) 이다.
 *
 * <p>거래가 어느 기간에 속하는지는 원장 거래의 effectiveAt(업무상 발생 시각)으로 정한다.
 * 저장소에는 마감한 기간만 남는다 (행이 있으면 마감된 기간이다). 기간은 오래된 것부터 차례로 마감하고,
 * 마감된 마지막 기간의 끝({@code closedThrough}) 이전으로는 새 거래를 기록할 수 없다.
 */
public final class AccountingPeriod {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final Long id;
    private final YearMonth month;
    private final Instant closedAt;

    private AccountingPeriod(Long id, YearMonth month, Instant closedAt) {
        this.id = id;
        this.month = Objects.requireNonNull(month, "month는 필수입니다.");
        this.closedAt = Objects.requireNonNull(closedAt, "closedAt은 필수입니다.");
    }

    /**
     * 지금 마감하는 기간.
     *
     * @throws LedgerPeriodCloseRejectedException 기간이 아직 끝나지 않은 경우
     */
    public static AccountingPeriod close(YearMonth month, Instant now) {
        if (endOf(month).isAfter(now)) {
            throw new LedgerPeriodCloseRejectedException(
                    month + " 기간이 아직 끝나지 않았습니다. (" + endOf(month) + " 부터 마감할 수 있습니다)");
        }
        return new AccountingPeriod(null, month, now);
    }

    public static AccountingPeriod reconstitute(Long id, YearMonth month, Instant closedAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new AccountingPeriod(id, month, closedAt);
    }

    /** "2026-11" 형식. 형식이 틀리면 {@link InvalidLedgerRequestException}. */
    public static YearMonth parseMonth(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidLedgerRequestException("기간은 필수입니다. (예: 2026-11)");
        }
        try {
            return YearMonth.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidLedgerRequestException("기간 형식이 올바르지 않습니다. (예: 2026-11, 입력: " + value + ")");
        }
    }

    /** 이 시각이 속한 기간 (한국 시간 기준 달) */
    public static YearMonth monthOf(Instant at) {
        return YearMonth.from(at.atZone(ZONE));
    }

    /** 기간 시작 (포함): 그달 1일 00:00 한국 시간 */
    public static Instant startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(ZONE).toInstant();
    }

    /** 기간 끝 (미포함): 다음 달 1일 00:00 한국 시간 */
    public static Instant endOf(YearMonth month) {
        return startOf(month.plusMonths(1));
    }

    public Long getId() {
        return id;
    }

    public YearMonth getMonth() {
        return month;
    }

    /** "2026-11" */
    public String getCode() {
        return month.toString();
    }

    public Instant getStartAt() {
        return startOf(month);
    }

    public Instant getEndAt() {
        return endOf(month);
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
