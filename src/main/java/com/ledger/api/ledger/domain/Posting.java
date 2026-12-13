package com.ledger.api.ledger.domain;

import java.util.Objects;

/** 분개 규칙이 만든 분개 한 줄: {@code account} 에 {@code direction} 으로 {@code amount}. */
public record Posting(AccountRef account, Direction direction, long amount) {

    public Posting {
        Objects.requireNonNull(account, "account는 필수입니다.");
        Objects.requireNonNull(direction, "direction은 필수입니다.");
        if (amount <= 0) {
            throw new IllegalArgumentException("분개 금액은 0보다 커야 합니다: " + amount);
        }
    }

    static Posting debit(AccountRef account, long amount) {
        return new Posting(account, Direction.DEBIT, amount);
    }

    static Posting credit(AccountRef account, long amount) {
        return new Posting(account, Direction.CREDIT, amount);
    }
}
