package com.ledger.api.ledger.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 시스템 계정과목 (회원과 무관한 회사 계정). 기동할 때 없는 것만 만든다.
 * 분개 규칙({@link LedgerEventType})은 이 상수로 계정을 가리키고, 저장소에서는 {@link #code()} 로 찾는다.
 */
public enum SystemAccount {
    ORDINARY_DEPOSIT("1100", "보통예금", AccountType.ASSET, Direction.DEBIT),
    CARD_RECEIVABLE("1111", "카드 매출채권", AccountType.ASSET, Direction.DEBIT),
    /** 미수금의 차감 계정이라 정상 잔액이 대변이다 */
    BAD_DEBT_ALLOWANCE("1119", "대손충당금", AccountType.ASSET, Direction.CREDIT),
    BANK_TRANSFER_RECEIVABLE("1120", "계좌이체 미수금", AccountType.ASSET, Direction.DEBIT),
    MOBILE_RECEIVABLE("1130", "휴대폰 결제 미수금", AccountType.ASSET, Direction.DEBIT),
    /** 계정만 두고 아직 쓰는 이벤트는 없다 */
    PREPAID_FUND("1140", "선불충전금 관리 자산", AccountType.ASSET, Direction.DEBIT),
    ACCRUED_REVENUE("1150", "미수수익", AccountType.ASSET, Direction.DEBIT),
    PREPAID_EXPENSE("1160", "선급비용", AccountType.ASSET, Direction.DEBIT),
    /** 결제완료 때 대변에 쌓고, 구매확정 때 판매자 예치금과 수수료 수익으로 나눈다 */
    ORDER_PAYMENT_HOLDING("2100", "주문결제보관금", AccountType.LIABILITY, Direction.CREDIT),
    /** 예치금을 쓴 주문의 예치금을 결제완료 전까지 묶어 둔다 */
    DEPOSIT_RESERVATION("2110", "예치금 결제 예약금", AccountType.LIABILITY, Direction.CREDIT),
    ACCRUED_EXPENSE("2200", "미지급비용", AccountType.LIABILITY, Direction.CREDIT),
    UNEARNED_REVENUE("2300", "선수수익", AccountType.LIABILITY, Direction.CREDIT),
    RETAINED_EARNINGS("3100", "이익잉여금", AccountType.EQUITY, Direction.CREDIT),
    FEE_REVENUE("4100", "판매수수료 수익", AccountType.REVENUE, Direction.CREDIT),
    COMMISSION_EXPENSE("5100", "지급수수료", AccountType.EXPENSE, Direction.DEBIT),
    BAD_DEBT_EXPENSE("5200", "대손상각비", AccountType.EXPENSE, Direction.DEBIT);

    private final String code;
    private final String accountName;
    private final AccountType type;
    private final Direction normalBalance;

    SystemAccount(String code, String accountName, AccountType type, Direction normalBalance) {
        this.code = code;
        this.accountName = accountName;
        this.type = type;
        this.normalBalance = normalBalance;
    }

    public static Optional<SystemAccount> ofCode(String code) {
        return Arrays.stream(values()).filter(a -> a.code.equals(code)).findFirst();
    }

    public String code() {
        return code;
    }

    public String accountName() {
        return accountName;
    }

    public AccountType type() {
        return type;
    }

    public Direction normalBalance() {
        return normalBalance;
    }
}
