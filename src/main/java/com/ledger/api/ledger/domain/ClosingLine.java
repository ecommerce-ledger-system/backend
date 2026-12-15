package com.ledger.api.ledger.domain;

import java.util.Objects;

/**
 * 마감 분개로 0 으로 만들 손익 계정과 마감 직전 잔액(정상 잔액 방향 기준, 음수일 수 있다).
 *
 * @param account 수익(REVENUE) 또는 비용(EXPENSE) 시스템 계정
 * @param balance 마감 직전 잔액
 */
public record ClosingLine(SystemAccount account, long balance) {

    public ClosingLine {
        Objects.requireNonNull(account, "account는 필수입니다.");
    }

    /** 손익 계정인가 (마감 분개 대상) */
    public static boolean isIncomeStatementAccount(AccountType type) {
        return type == AccountType.REVENUE || type == AccountType.EXPENSE;
    }
}
