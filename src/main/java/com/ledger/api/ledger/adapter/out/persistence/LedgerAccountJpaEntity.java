package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.AccountType;
import com.ledger.api.ledger.domain.Direction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/** 계정과목. 만든 뒤 바뀌지 않는다. 회원 계정은 (owner_type, owner_id) 로 회원당 하나다. */
@Entity
@Table(name = "ledger_accounts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ledger_accounts_code", columnNames = "account_code"),
        @UniqueConstraint(name = "uk_ledger_accounts_owner", columnNames = {"owner_type", "owner_id"})
})
public class LedgerAccountJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "account_id")
    private Long id;

    @Column(name = "account_code", nullable = false, updatable = false, length = 100)
    private String code;

    @Column(name = "account_name", nullable = false, updatable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, updatable = false, length = 20)
    private AccountType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "normal_balance", nullable = false, updatable = false, length = 6)
    private Direction normalBalance;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "owner_type", updatable = false, length = 20)
    private String ownerType;

    @Column(name = "owner_id", updatable = false)
    private Long ownerId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerAccountJpaEntity() {
    }

    LedgerAccountJpaEntity(String code, String name, AccountType type, Direction normalBalance, String currency,
                           String ownerType, Long ownerId, Instant createdAt) {
        this.code = code;
        this.name = name;
        this.type = type;
        this.normalBalance = normalBalance;
        this.currency = currency;
        this.ownerType = ownerType;
        this.ownerId = ownerId;
        this.createdAt = createdAt;
    }

    Long getId() {
        return id;
    }

    String getCode() {
        return code;
    }

    String getName() {
        return name;
    }

    AccountType getType() {
        return type;
    }

    Direction getNormalBalance() {
        return normalBalance;
    }

    String getCurrency() {
        return currency;
    }

    String getOwnerType() {
        return ownerType;
    }

    Long getOwnerId() {
        return ownerId;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
