package com.ledger.api.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeePolicyTest {

    @ParameterizedTest(name = "{0}원 → 수수료 {1}원")
    @CsvSource({
            "10000, 1000",
            "1, 0",
            "9, 0",
            "10, 1",
            "19, 1",
            "12345, 1234",
    })
    @DisplayName("수수료는 10%이고 원 미만은 버린다")
    void tenPercentFloor(long total, long expectedFee) {
        FeePolicy.FeeBreakdown breakdown = FeePolicy.calculate(total);

        assertThat(breakdown.fee()).isEqualTo(expectedFee);
        assertThat(breakdown.amount() + breakdown.fee()).isEqualTo(total);
    }

    @Test
    @DisplayName("Long 최댓값 근처에서도 넘치지 않는다")
    void noOverflow() {
        FeePolicy.FeeBreakdown breakdown = FeePolicy.calculate(Long.MAX_VALUE);

        assertThat(breakdown.fee()).isEqualTo(Long.MAX_VALUE / 10);
        assertThat(breakdown.amount() + breakdown.fee()).isEqualTo(Long.MAX_VALUE);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    @DisplayName("0원 이하는 계산하지 않는다")
    void rejectsNonPositive(long total) {
        assertThatThrownBy(() -> FeePolicy.calculate(total)).isInstanceOf(IllegalArgumentException.class);
    }
}
