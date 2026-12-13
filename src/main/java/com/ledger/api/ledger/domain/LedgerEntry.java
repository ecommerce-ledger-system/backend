package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.util.Objects;

/** 분개 한 줄. 한 번 기록하면 바꾸지 않는다. */
public class LedgerEntry {

    private final Long id;
    /** 새 분개는 null, 거래를 저장할 때 채워진다 */
    private final Long transactionId;
    private final long accountId;
    private final Direction direction;
    private final long amount;
    private final Instant createdAt;

    private LedgerEntry(Long id, Long transactionId, long accountId, Direction direction, long amount,
                        Instant createdAt) {
        if (amount <= 0) {
            throw new IllegalArgumentException("분개 금액은 0보다 커야 합니다: " + amount);
        }
        this.id = id;
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.direction = Objects.requireNonNull(direction, "direction은 필수입니다.");
        this.amount = amount;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
    }

    static LedgerEntry create(long accountId, Direction direction, long amount, Instant now) {
        return new LedgerEntry(null, null, accountId, direction, amount, now);
    }

    public static LedgerEntry reconstitute(Long id, Long transactionId, long accountId, Direction direction,
                                           long amount, Instant createdAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        Objects.requireNonNull(transactionId, "transactionId는 필수입니다.");
        return new LedgerEntry(id, transactionId, accountId, direction, amount, createdAt);
    }

    public Long getId() {
        return id;
    }

    public Long getTransactionId() {
        return transactionId;
    }

    public long getAccountId() {
        return accountId;
    }

    public Direction getDirection() {
        return direction;
    }

    public long getAmount() {
        return amount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
