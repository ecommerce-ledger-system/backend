package com.ledger.api.common.time;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 평소에는 기준 시계를 따르고, {@link #at} 안에서만 그 스레드의 현재 시각을 정해 둔 시각으로 바꾸는 시계.
 *
 * <p>개발용 샘플 데이터(과거 날짜의 주문·원장 기록)를 실제 유스케이스로 만들 때 쓴다.
 * 바꾼 시각은 호출한 스레드에만 보이므로, 그동안 들어온 다른 요청은 실제 시각을 쓴다.
 */
public class OverridableClock extends Clock {

    private final Clock base;
    private final ThreadLocal<Instant> fixed = new ThreadLocal<>();

    public OverridableClock(Clock base) {
        this.base = Objects.requireNonNull(base, "base는 필수입니다.");
    }

    /** 이 스레드에서 {@code work} 를 실행하는 동안만 현재 시각을 {@code instant} 로 둔다. */
    public <T> T at(Instant instant, Supplier<T> work) {
        Instant previous = fixed.get();
        fixed.set(Objects.requireNonNull(instant, "instant는 필수입니다."));
        try {
            return work.get();
        } finally {
            if (previous == null) {
                fixed.remove();
            } else {
                fixed.set(previous);
            }
        }
    }

    /** 이 스레드에서 {@link #at} 으로 정해 둔 시각. 없으면 빈 값 (실제 시각을 쓰는 중). */
    public java.util.Optional<Instant> overridden() {
        return java.util.Optional.ofNullable(fixed.get());
    }

    @Override
    public Instant instant() {
        Instant instant = fixed.get();
        return instant != null ? instant : base.instant();
    }

    @Override
    public ZoneId getZone() {
        return base.getZone();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new OverridableClock(base.withZone(zone));
    }
}
