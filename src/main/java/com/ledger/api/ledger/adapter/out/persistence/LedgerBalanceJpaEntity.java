package com.ledger.api.ledger.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 계정별 잔액. 전기는 쓰기 잠금(SELECT … FOR UPDATE)으로 읽은 뒤 갱신하므로 동시 전기는 줄을 선다.
 * version 은 잔액이 바뀐 횟수다 (낙관적 잠금에 쓰지 않는다).
 */
@Entity
@Table(name = "ledger_balances")
public class LedgerBalanceJpaEntity {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "debit_total", nullable = false)
    private long debitTotal;

    @Column(name = "credit_total", nullable = false)
    private long creditTotal;

    @Column(nullable = false)
    private long balance;

    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LedgerBalanceJpaEntity() {
    }

    LedgerBalanceJpaEntity(Long accountId, Instant updatedAt) {
        this.accountId = accountId;
        this.updatedAt = updatedAt;
    }

    void update(long debitTotal, long creditTotal, long balance, long version, Instant updatedAt) {
        this.debitTotal = debitTotal;
        this.creditTotal = creditTotal;
        this.balance = balance;
        this.version = version;
        this.updatedAt = updatedAt;
    }

    Long getAccountId() {
        return accountId;
    }

    long getDebitTotal() {
        return debitTotal;
    }

    long getCreditTotal() {
        return creditTotal;
    }

    long getBalance() {
        return balance;
    }

    long getVersion() {
        return version;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
