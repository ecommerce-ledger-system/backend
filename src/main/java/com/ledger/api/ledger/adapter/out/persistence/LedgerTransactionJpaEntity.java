package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.LedgerEventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** 원장 거래. INSERT 만 한다. (event_type, event_id) 가 유일해 같은 이벤트는 한 번만 기록된다. */
@Entity
@Table(name = "ledger_transactions",
        uniqueConstraints = @UniqueConstraint(name = "uk_ledger_transactions_event", columnNames = {"event_type", "event_id"}),
        indexes = {
                @Index(name = "idx_ledger_transactions_reference", columnList = "reference_id"),
                // 기간 집계·마감선 확인 (effective_at 범위 조회)
                @Index(name = "idx_ledger_transactions_effective", columnList = "effective_at")
        })
public class LedgerTransactionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "transaction_id")
    private Long id;

    // varchar 로 둔다. H2 에서 Hibernate 기본 매핑은 DB ENUM 타입이라, ddl-auto=update 로는 이벤트 종류를 추가해도
    // 기존 DB 의 허용 값이 늘지 않아 새 이벤트를 저장하지 못한다.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "event_type", nullable = false, updatable = false, length = 50)
    private LedgerEventType eventType;

    @Column(name = "event_id", nullable = false, updatable = false, length = 100)
    private String eventId;

    @Column(name = "reference_id", nullable = false, updatable = false, length = 100)
    private String referenceId;

    @Column(name = "effective_at", nullable = false, updatable = false)
    private Instant effectiveAt;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(updatable = false, length = 200)
    private String memo;

    /** 역분개면 원 거래 id (같은 거래의 역분개는 (REVERSAL, 원 거래 id) 유일 제약으로 하나뿐이다) */
    @Column(name = "reversal_of", updatable = false)
    private Long reversalOf;

    protected LedgerTransactionJpaEntity() {
    }

    LedgerTransactionJpaEntity(LedgerEventType eventType, String eventId, String referenceId, Instant effectiveAt,
                               Instant recordedAt, String memo, Long reversalOf) {
        this.eventType = eventType;
        this.eventId = eventId;
        this.referenceId = referenceId;
        this.effectiveAt = effectiveAt;
        this.recordedAt = recordedAt;
        this.memo = memo;
        this.reversalOf = reversalOf;
    }

    Long getId() {
        return id;
    }

    LedgerEventType getEventType() {
        return eventType;
    }

    String getEventId() {
        return eventId;
    }

    String getReferenceId() {
        return referenceId;
    }

    Instant getEffectiveAt() {
        return effectiveAt;
    }

    Instant getRecordedAt() {
        return recordedAt;
    }

    String getMemo() {
        return memo;
    }

    Long getReversalOf() {
        return reversalOf;
    }
}
