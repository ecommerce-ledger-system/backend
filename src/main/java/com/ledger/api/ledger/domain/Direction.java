package com.ledger.api.ledger.domain;

/** 분개 방향: 차변 / 대변 */
public enum Direction {
    DEBIT,
    CREDIT;

    public Direction opposite() {
        return this == DEBIT ? CREDIT : DEBIT;
    }
}
