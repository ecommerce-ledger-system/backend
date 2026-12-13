package com.ledger.api.ledger.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LedgerBalanceTest {

    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    private static LedgerAccount account(LedgerAccount fresh, long id) {
        return LedgerAccount.reconstitute(id, fresh.getCode(), fresh.getName(), fresh.getType(), fresh.getNormalBalance(),
                fresh.getCurrency(), fresh.getOwnerType(), fresh.getOwnerId(), fresh.getCreatedAt());
    }

    @Test
    @DisplayName("잔액은 정상 잔액 방향 기준: 자산은 차변 - 대변, 부채는 대변 - 차변")
    void normalBalance() {
        LedgerAccount asset = account(LedgerAccount.system(SystemAccount.CARD_RECEIVABLE, NOW), 1L);
        LedgerAccount liability = account(LedgerAccount.system(SystemAccount.ORDER_PAYMENT_HOLDING, NOW), 2L);
        LedgerBalance a = LedgerBalance.opened(1L, NOW);
        LedgerBalance l = LedgerBalance.opened(2L, NOW);

        a.post(asset, 1_000, 300, NOW);
        l.post(liability, 300, 1_000, NOW);

        assertThat(a.getBalance()).isEqualTo(700);
        assertThat(l.getBalance()).isEqualTo(700);
        assertThat(a.getDebitTotal()).isEqualTo(1_000);
        assertThat(a.getCreditTotal()).isEqualTo(300);
        assertThat(a.getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("회원 예치금은 0 아래로 내려가지 않고, 바뀌지도 않는다")
    void memberCannotGoNegative() {
        LedgerAccount member = account(LedgerAccount.memberDeposit(7L, NOW), 3L);
        LedgerBalance balance = LedgerBalance.opened(3L, NOW);
        balance.post(member, 0, 1_000, NOW);

        assertThatThrownBy(() -> balance.post(member, 1_001, 0, NOW))
                .isInstanceOf(InsufficientDepositException.class)
                .hasMessageContaining("잔액 1000원").hasMessageContaining("사용 1001원");
        assertThat(balance.getBalance()).isEqualTo(1_000);
        assertThat(balance.getVersion()).isEqualTo(1);

        balance.post(member, 1_000, 0, NOW);
        assertThat(balance.getBalance()).isZero();
    }

    @Test
    @DisplayName("시스템 계정은 잔액이 음수가 될 수 있다")
    void systemCanGoNegative() {
        LedgerAccount holding = account(LedgerAccount.system(SystemAccount.ORDER_PAYMENT_HOLDING, NOW), 2L);
        LedgerBalance balance = LedgerBalance.opened(2L, NOW);

        balance.post(holding, 500, 0, NOW);

        assertThat(balance.getBalance()).isEqualTo(-500);
    }

    @Test
    @DisplayName("회원 계정 코드는 10000 + 회원 id")
    void memberCode() {
        assertThat(LedgerAccount.memberDeposit(42L, NOW).getCode()).isEqualTo("10042");
    }

    @Test
    @DisplayName("수정 전 잔액은 지정한 금액을 뺀 값이고 원래 잔액은 그대로다")
    void without() {
        LedgerAccount expense = account(LedgerAccount.system(SystemAccount.COMMISSION_EXPENSE, NOW), 4L);
        LedgerBalance balance = LedgerBalance.opened(4L, NOW);
        balance.post(expense, 800, 0, NOW);

        LedgerBalance before = balance.without(expense, 300, 0);

        assertThat(before.getBalance()).isEqualTo(500);
        assertThat(before.getDebitTotal()).isEqualTo(500);
        assertThat(balance.getBalance()).isEqualTo(800);
    }
}
