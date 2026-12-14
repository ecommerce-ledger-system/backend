package com.ledger.api.ledger.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 회계 기간: 한국 시간 기준 달, 마감 가능 시점. */
class AccountingPeriodTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);

    @Test
    @DisplayName("기간은 한국 시간 1일 00:00 부터 다음 달 1일 00:00 전까지다")
    void boundaries() {
        assertThat(AccountingPeriod.startOf(NOV)).isEqualTo(Instant.parse("2026-10-31T15:00:00Z"));
        assertThat(AccountingPeriod.endOf(NOV)).isEqualTo(Instant.parse("2026-11-30T15:00:00Z"));
    }

    @Test
    @DisplayName("시각이 속한 달은 한국 시간으로 정한다")
    void monthOf() {
        assertThat(AccountingPeriod.monthOf(Instant.parse("2026-11-30T14:59:59Z"))).isEqualTo(NOV);
        assertThat(AccountingPeriod.monthOf(Instant.parse("2026-11-30T15:00:00Z"))).isEqualTo(YearMonth.of(2026, 12));
        assertThat(AccountingPeriod.monthOf(Instant.parse("2026-10-31T15:00:00Z"))).isEqualTo(NOV);
    }

    @Test
    @DisplayName("기간이 끝난 뒤에만 마감할 수 있다")
    void closeAfterEnd() {
        Instant end = AccountingPeriod.endOf(NOV);
        assertThatThrownBy(() -> AccountingPeriod.close(NOV, end.minusSeconds(1)))
                .isInstanceOf(LedgerPeriodCloseRejectedException.class)
                .hasMessageContaining("아직 끝나지 않았습니다");

        AccountingPeriod closed = AccountingPeriod.close(NOV, end);
        assertThat(closed.getCode()).isEqualTo("2026-11");
        assertThat(closed.getClosedAt()).isEqualTo(end);
    }

    @Test
    void parseMonth() {
        assertThat(AccountingPeriod.parseMonth(" 2026-11 ")).isEqualTo(NOV);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-13", "2026/11", "202611", "abc"})
    @DisplayName("형식이 틀린 기간은 400 으로 번역되는 예외")
    void parseMonthInvalid(String value) {
        assertThatThrownBy(() -> AccountingPeriod.parseMonth(value))
                .isInstanceOf(InvalidLedgerRequestException.class);
    }
}
