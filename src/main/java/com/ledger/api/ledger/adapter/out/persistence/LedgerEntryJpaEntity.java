package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.Direction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/** 분개 한 줄. INSERT 만 한다. */
@Entity
@Table(name = "ledger_entries", indexes = {
        @Index(name = "idx_ledger_entries_account", columnList = "account_id, entry_id"),
        @Index(name = "idx_ledger_entries_transaction", columnList = "transaction_id")
})
public class LedgerEntryJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "entry_id")
    private Long id;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private Long transactionId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 6)
    private Direction direction;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerEntryJpaEntity() {
    }

    LedgerEntryJpaEntity(Long transactionId, Long accountId, Direction direction, long amount, Instant createdAt) {
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.direction = direction;
        this.amount = amount;
        this.createdAt = createdAt;
    }

    Long getId() {
        return id;
    }

    Long getTransactionId() {
        return transactionId;
    }

    Long getAccountId() {
        return accountId;
    }

    Direction getDirection() {
        return direction;
    }

    long getAmount() {
        return amount;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
