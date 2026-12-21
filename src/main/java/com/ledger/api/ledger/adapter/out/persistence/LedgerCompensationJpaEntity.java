package com.ledger.api.ledger.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/** 끝나지 않은 보상 역분개 (원장 거래를 되돌리지 못한 경우). */
@Entity
@Table(name = "ledger_compensation", indexes = @Index(name = "ix_ledger_compensation_done_at", columnList = "doneAt"))
public class LedgerCompensationJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long transactionId;

    @Column(length = 300)
    private String memo;

    @Column(nullable = false)
    private int attempts;

    @Column(length = 500)
    private String lastError;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant doneAt;

    protected LedgerCompensationJpaEntity() {
    }

    LedgerCompensationJpaEntity(Long id, long transactionId, String memo, int attempts, String lastError,
                                Instant createdAt, Instant updatedAt, Instant doneAt) {
        this.id = id;
        this.transactionId = transactionId;
        this.memo = memo;
        this.attempts = attempts;
        this.lastError = lastError;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.doneAt = doneAt;
    }

    Long getId() {
        return id;
    }

    long getTransactionId() {
        return transactionId;
    }

    String getMemo() {
        return memo;
    }

    int getAttempts() {
        return attempts;
    }

    String getLastError() {
        return lastError;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }

    Instant getDoneAt() {
        return doneAt;
    }
}
