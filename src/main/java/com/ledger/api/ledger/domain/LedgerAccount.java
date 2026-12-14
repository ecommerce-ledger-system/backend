package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;

/**
 * 계정과목. 시스템 계정({@link SystemAccount})과 회원 계정(회원 예치금, 회원당 하나)이 있다.
 * 만든 뒤 바뀌지 않는다.
 */
public class LedgerAccount {

    public static final String OWNER_MEMBER = "MEMBER";
    public static final String DEFAULT_CURRENCY = "KRW";
    /** 회원 계정 코드 = 10000 + 회원 id. 시스템 계정(네 자리)과 겹치지 않는다. */
    static final long MEMBER_CODE_BASE = 10_000L;

    /** 화면·시산표 순서: 시스템 계정 먼저, 그다음 코드 순 (짧은 코드 먼저) */
    public static final Comparator<LedgerAccount> DISPLAY_ORDER = Comparator
            .comparing(LedgerAccount::isMemberAccount)
            .thenComparingInt(a -> a.getCode().length())
            .thenComparing(LedgerAccount::getCode);

    private final Long id;
    private final String code;
    private final String name;
    private final AccountType type;
    private final Direction normalBalance;
    private final String currency;
    /** 회원 계정이면 MEMBER, 시스템 계정이면 null */
    private final String ownerType;
    private final Long ownerId;
    private final Instant createdAt;

    private LedgerAccount(Long id, String code, String name, AccountType type, Direction normalBalance,
                          String currency, String ownerType, Long ownerId, Instant createdAt) {
        if ((ownerType == null) != (ownerId == null)) {
            throw new IllegalArgumentException("ownerType 과 ownerId 는 함께 있거나 함께 없어야 합니다.");
        }
        this.id = id;
        this.code = Objects.requireNonNull(code, "code는 필수입니다.");
        this.name = Objects.requireNonNull(name, "name은 필수입니다.");
        this.type = Objects.requireNonNull(type, "type은 필수입니다.");
        this.normalBalance = Objects.requireNonNull(normalBalance, "normalBalance는 필수입니다.");
        this.currency = Objects.requireNonNull(currency, "currency는 필수입니다.");
        this.ownerType = ownerType;
        this.ownerId = ownerId;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
    }

    public static LedgerAccount system(SystemAccount account, Instant now) {
        return new LedgerAccount(null, account.code(), account.accountName(), account.type(), account.normalBalance(),
                DEFAULT_CURRENCY, null, null, now);
    }

    /** 회원 예치금 계정 (부채, 대변 잔액). */
    public static LedgerAccount memberDeposit(long memberId, Instant now) {
        return new LedgerAccount(null, String.valueOf(MEMBER_CODE_BASE + memberId), "회원 예치금 (회원 #" + memberId + ")",
                AccountType.LIABILITY, Direction.CREDIT, DEFAULT_CURRENCY, OWNER_MEMBER, memberId, now);
    }

    public static LedgerAccount reconstitute(Long id, String code, String name, AccountType type, Direction normalBalance,
                                             String currency, String ownerType, Long ownerId, Instant createdAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new LedgerAccount(id, code, name, type, normalBalance, currency, ownerType, ownerId, createdAt);
    }

    /** 회원 계정이면 잔액이 0 아래로 내려갈 수 없다 (예치금보다 많이 쓸 수 없다). */
    public boolean isMemberAccount() {
        return ownerType != null;
    }

    /** 정상 잔액 방향 기준 잔액 변화: DEBIT 계정 = 차변 - 대변, CREDIT 계정 = 대변 - 차변 */
    public long balanceChange(long debit, long credit) {
        return normalBalance == Direction.DEBIT ? debit - credit : credit - debit;
    }

    public boolean isNew() {
        return id == null;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public AccountType getType() {
        return type;
    }

    public Direction getNormalBalance() {
        return normalBalance;
    }

    public String getCurrency() {
        return currency;
    }

    public String getOwnerType() {
        return ownerType;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
