package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * 계정 잔액 (ledger_balances). 분개를 기록하는 트랜잭션에서 같이 갱신한다 (전기).
 * balance 는 계정의 정상 잔액 방향 기준이다. version 은 잔액이 바뀐 횟수다.
 */
public class LedgerBalance {

    private final long accountId;
    private long debitTotal;
    private long creditTotal;
    private long balance;
    private long version;
    private Instant updatedAt;

    private LedgerBalance(long accountId, long debitTotal, long creditTotal, long balance, long version,
                          Instant updatedAt) {
        this.accountId = accountId;
        this.debitTotal = debitTotal;
        this.creditTotal = creditTotal;
        this.balance = balance;
        this.version = version;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt은 필수입니다.");
    }

    /** 새 계정의 잔액 (0원) */
    public static LedgerBalance opened(long accountId, Instant now) {
        return new LedgerBalance(accountId, 0, 0, 0, 0, now);
    }

    public static LedgerBalance reconstitute(long accountId, long debitTotal, long creditTotal, long balance,
                                             long version, Instant updatedAt) {
        return new LedgerBalance(accountId, debitTotal, creditTotal, balance, version, updatedAt);
    }

    /**
     * 전기: 차변·대변 합과 잔액을 더한다.
     *
     * @throws InsufficientDepositException 회원 계정의 잔액이 0 아래로 내려가는 경우 (바꾸지 않는다)
     */
    public void post(LedgerAccount account, long debit, long credit, Instant now) {
        if (account.getId() == null || account.getId() != accountId) {
            throw new IllegalArgumentException("다른 계정의 잔액입니다: account=" + account.getId() + ", balance=" + accountId);
        }
        long next = Math.addExact(balance, account.balanceChange(debit, credit));
        if (account.isMemberAccount() && next < 0) {
            throw new InsufficientDepositException(account.getOwnerId(), balance, debit - credit);
        }
        this.debitTotal = Math.addExact(debitTotal, debit);
        this.creditTotal = Math.addExact(creditTotal, credit);
        this.balance = next;
        this.version++;
        this.updatedAt = now;
    }

    /** 지정한 차변·대변 금액을 뺀 잔액 (수정 전 시산표용, 이 객체는 그대로) */
    public LedgerBalance without(LedgerAccount account, long debit, long credit) {
        return new LedgerBalance(accountId, debitTotal - debit, creditTotal - credit,
                balance - account.balanceChange(debit, credit), version, updatedAt);
    }

    public long getAccountId() {
        return accountId;
    }

    public long getDebitTotal() {
        return debitTotal;
    }

    public long getCreditTotal() {
        return creditTotal;
    }

    public long getBalance() {
        return balance;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
