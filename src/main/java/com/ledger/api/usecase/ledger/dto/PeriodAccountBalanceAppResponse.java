package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.PeriodBalance;
import com.ledger.api.ledger.domain.PeriodTrialBalance;

/** 기간 시산표의 계정 한 줄. 잔액은 정상 잔액 방향 기준이다. */
public record PeriodAccountBalanceAppResponse(
        long accountId,
        String accountCode,
        String accountName,
        String accountType,
        String normalBalance,
        String ownerType,
        Long ownerId,
        long openingBalance,
        long periodDebit,
        long periodCredit,
        long adjustingDebit,
        long adjustingCredit,
        long closingDebit,
        long closingCredit,
        long unadjustedClosingBalance,
        long preClosingBalance,
        long closingBalance
) {
    public static PeriodAccountBalanceAppResponse from(PeriodTrialBalance.Line line) {
        LedgerAccount a = line.account();
        PeriodBalance b = line.balance();
        return new PeriodAccountBalanceAppResponse(a.getId(), a.getCode(), a.getName(), a.getType().name(),
                a.getNormalBalance().name(), a.getOwnerType(), a.getOwnerId(), b.openingBalance(), b.periodDebit(),
                b.periodCredit(), b.adjustingDebit(), b.adjustingCredit(), b.closingDebit(), b.closingCredit(),
                line.unadjustedClosingBalance(), line.preClosingBalance(), b.closingBalance());
    }
}
