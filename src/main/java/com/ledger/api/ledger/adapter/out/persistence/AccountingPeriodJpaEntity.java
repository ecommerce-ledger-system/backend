package com.ledger.api.ledger.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * 마감한 회계 기간 (한국 시간 기준 한 달). 마감할 때 INSERT 만 한다.
 * start_at·end_at 은 period_code 로 정해지지만, 마감선(max end_at)과 범위 조회를 위해 함께 저장한다.
 */
@Entity
@Table(name = "accounting_periods", uniqueConstraints = {
        @UniqueConstraint(name = "uk_accounting_periods_code", columnNames = "period_code"),
        @UniqueConstraint(name = "uk_accounting_periods_start", columnNames = "start_at")
})
public class AccountingPeriodJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "period_id")
    private Long id;

    /** "2026-11" */
    @Column(name = "period_code", nullable = false, updatable = false, length = 7)
    private String code;

    @Column(name = "start_at", nullable = false, updatable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false, updatable = false)
    private Instant endAt;

    @Column(name = "closed_at", nullable = false, updatable = false)
    private Instant closedAt;

    protected AccountingPeriodJpaEntity() {
    }

    AccountingPeriodJpaEntity(String code, Instant startAt, Instant endAt, Instant closedAt) {
        this.code = code;
        this.startAt = startAt;
        this.endAt = endAt;
        this.closedAt = closedAt;
    }

    Long getId() {
        return id;
    }

    String getCode() {
        return code;
    }

    Instant getStartAt() {
        return startAt;
    }

    Instant getEndAt() {
        return endAt;
    }

    Instant getClosedAt() {
        return closedAt;
    }
}
