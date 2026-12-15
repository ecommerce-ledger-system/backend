package com.ledger.api.common.time;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class OverridableClockTest {

    private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");
    private static final Instant PAST = Instant.parse("2026-11-03T01:00:00Z");

    private final OverridableClock clock = new OverridableClock(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    @DisplayName("at 안에서만 정해 둔 시각을 쓰고, 끝나면 기준 시계로 돌아온다. 중첩하면 바깥 시각으로 돌아온다")
    void overridesOnlyInside() {
        assertThat(clock.instant()).isEqualTo(NOW);
        Instant inner = PAST.plusSeconds(60);
        clock.at(PAST, () -> {
            assertThat(Instant.now(clock)).isEqualTo(PAST);
            clock.at(inner, () -> assertThat(clock.instant()).isEqualTo(inner));
            assertThat(clock.instant()).isEqualTo(PAST);
            return null;
        });
        assertThat(clock.instant()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("바꾼 시각은 호출한 스레드에만 보인다")
    void otherThreadsSeeBaseClock() {
        Instant seenByOtherThread = clock.at(PAST, () -> CompletableFuture.supplyAsync(clock::instant).join());
        assertThat(seenByOtherThread).isEqualTo(NOW);
    }

    @Test
    @DisplayName("예외가 나도 기준 시계로 돌아온다")
    void restoresAfterException() {
        try {
            clock.at(PAST, () -> {
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException ignored) {
            // expected
        }
        assertThat(clock.instant()).isEqualTo(NOW);
    }
}
