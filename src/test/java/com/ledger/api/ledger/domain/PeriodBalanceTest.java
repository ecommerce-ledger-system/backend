package com.ledger.api.ledger.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 기간 잔액: 기초 잔액 + 기간 분개, 정상 잔액 방향, 수정 전 잔액. */
class PeriodBalanceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    private static final LedgerAccount EXPENSE = LedgerAccount.reconstitute(5L, "5100", "지급수수료",
            AccountType.EXPENSE, Direction.DEBIT, "KRW", null, null, NOW);
    private static final LedgerAccount MEMBER = LedgerAccount.reconstitute(20L, "10007", "회원 예치금 (회원 #7)",
            AccountType.LIABILITY, Direction.CREDIT, "KRW", LedgerAccount.OWNER_MEMBER, 7L, NOW);

    @Test
    @DisplayName("대변 계정: 기말 = 기초 + 대변 - 차변")
    void creditAccount() {
        PeriodBalance b = PeriodBalance.of(MEMBER, 1_000, new AccountMovement(20L, 300, 2_000, 0, 0, 0, 0));

        assertThat(b.closingBalance()).isEqualTo(2_700);
        assertThat(b.isEmpty()).isFalse();
    }

    @Test
    @DisplayName("수정 전 기말 잔액은 결산 정리 분개 몫을 뺀 잔액이다")
    void unadjusted() {
        PeriodBalance b = PeriodBalance.of(EXPENSE, 500, new AccountMovement(5L, 1_700, 0, 1_200, 0, 0, 0));

        assertThat(b.closingBalance()).isEqualTo(2_200);
        assertThat(new PeriodTrialBalance.Line(EXPENSE, b).unadjustedClosingBalance()).isEqualTo(1_000);
    }

    @Test
    @DisplayName("마감 분개 후 손익 계정 기말 잔액은 0, 마감 분개 전 잔액은 그 기간 손익이다")
    void closed() {
        // 비용 1,700 (그중 정리 분개 1,200) → 마감 분개 대변 1,700
        PeriodBalance b = PeriodBalance.of(EXPENSE, 0, new AccountMovement(5L, 1_700, 1_700, 1_200, 0, 0, 1_700));
        PeriodTrialBalance.Line line = new PeriodTrialBalance.Line(EXPENSE, b);

        assertThat(b.closingBalance()).isZero();
        assertThat(line.preClosingBalance()).isEqualTo(1_700);
        assertThat(line.unadjustedClosingBalance()).isEqualTo(500);
    }

    @Test
    @DisplayName("역분개는 원 거래 종류로 센다: 정리 분개의 역분개는 정리 분개 몫, 마감 분개의 역분개는 마감 분개 몫")
    void reversalCategory() {
        assertThat(AccountMovement.of(5L, Direction.CREDIT, 300, LedgerEventType.REVERSAL, LedgerEventType.ADJUSTING_ENTRY))
                .isEqualTo(new AccountMovement(5L, 0, 300, 0, 300, 0, 0));
        assertThat(AccountMovement.of(5L, Direction.DEBIT, 300, LedgerEventType.REVERSAL, LedgerEventType.CLOSING_ENTRY))
                .isEqualTo(new AccountMovement(5L, 300, 0, 0, 0, 300, 0));
        assertThat(AccountMovement.of(5L, Direction.DEBIT, 300, LedgerEventType.REVERSAL, LedgerEventType.DEPOSIT_CHARGED))
                .isEqualTo(new AccountMovement(5L, 300, 0, 0, 0, 0, 0));
    }

    @Test
    void closingCannotExceedTotal() {
        assertThatThrownBy(() -> new AccountMovement(5L, 100, 0, 50, 0, 60, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("기초 잔액도 분개도 없으면 비어 있다 (저장하지 않는다)")
    void empty() {
        assertThat(PeriodBalance.of(MEMBER, 0, AccountMovement.none(20L)).isEmpty()).isTrue();
        // 분개가 서로 상쇄돼 잔액 0 이어도 분개가 있었으면 남긴다
        assertThat(PeriodBalance.of(MEMBER, 0, new AccountMovement(20L, 100, 100, 0, 0, 0, 0)).isEmpty()).isFalse();
    }

    @Test
    void otherAccount() {
        assertThatThrownBy(() -> PeriodBalance.of(MEMBER, 0, AccountMovement.none(5L)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void adjustingCannotExceedTotal() {
        assertThatThrownBy(() -> new AccountMovement(5L, 100, 0, 200, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
