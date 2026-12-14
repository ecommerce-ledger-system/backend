package com.ledger.api.ledger.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.io.Serializable;
import java.util.Objects;

/**
 * 기간별 계정 잔액. 기간을 마감할 때 INSERT 만 한다.
 * 기초 잔액도 없고 그 기간 분개도 없는 계정은 행을 만들지 않는다 (행이 없으면 모두 0).
 *
 * <p>키를 직접 채우므로 {@link Persistable} 로 새 행임을 알린다 (저장 전에 행마다 SELECT 하지 않도록).
 */
@Entity
@Table(name = "period_balances")
@IdClass(PeriodBalanceJpaEntity.Key.class)
public class PeriodBalanceJpaEntity implements Persistable<PeriodBalanceJpaEntity.Key> {

    @Transient
    private boolean isNew = true;

    @Id
    @Column(name = "period_id")
    private Long periodId;

    @Id
    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "opening_balance", nullable = false, updatable = false)
    private long openingBalance;

    @Column(name = "period_debit", nullable = false, updatable = false)
    private long periodDebit;

    @Column(name = "period_credit", nullable = false, updatable = false)
    private long periodCredit;

    @Column(name = "adjusting_debit", nullable = false, updatable = false)
    private long adjustingDebit;

    @Column(name = "adjusting_credit", nullable = false, updatable = false)
    private long adjustingCredit;

    /** 마감 분개 몫. 마감 분개 전에 만든 행은 0 이다 */
    @Column(name = "closing_debit", nullable = false, updatable = false, columnDefinition = "bigint default 0 not null")
    private long closingDebit;

    @Column(name = "closing_credit", nullable = false, updatable = false, columnDefinition = "bigint default 0 not null")
    private long closingCredit;

    @Column(name = "closing_balance", nullable = false, updatable = false)
    private long closingBalance;

    protected PeriodBalanceJpaEntity() {
    }

    PeriodBalanceJpaEntity(Long periodId, Long accountId, long openingBalance, long periodDebit, long periodCredit,
                           long adjustingDebit, long adjustingCredit, long closingDebit, long closingCredit,
                           long closingBalance) {
        this.periodId = periodId;
        this.accountId = accountId;
        this.openingBalance = openingBalance;
        this.periodDebit = periodDebit;
        this.periodCredit = periodCredit;
        this.adjustingDebit = adjustingDebit;
        this.adjustingCredit = adjustingCredit;
        this.closingDebit = closingDebit;
        this.closingCredit = closingCredit;
        this.closingBalance = closingBalance;
    }

    @Override
    public Key getId() {
        return new Key(periodId, accountId);
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    Long getPeriodId() {
        return periodId;
    }

    Long getAccountId() {
        return accountId;
    }

    long getOpeningBalance() {
        return openingBalance;
    }

    long getPeriodDebit() {
        return periodDebit;
    }

    long getPeriodCredit() {
        return periodCredit;
    }

    long getAdjustingDebit() {
        return adjustingDebit;
    }

    long getAdjustingCredit() {
        return adjustingCredit;
    }

    long getClosingDebit() {
        return closingDebit;
    }

    long getClosingCredit() {
        return closingCredit;
    }

    long getClosingBalance() {
        return closingBalance;
    }

    /** 복합 키 (period_id, account_id) */
    public static class Key implements Serializable {

        private Long periodId;
        private Long accountId;

        protected Key() {
        }

        Key(Long periodId, Long accountId) {
            this.periodId = periodId;
            this.accountId = accountId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(periodId, k.periodId) && Objects.equals(accountId, k.accountId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(periodId, accountId);
        }
    }
}
