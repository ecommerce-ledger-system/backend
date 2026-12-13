package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.AccountBalance;

import java.time.Instant;

/** 계정과 잔액. balance 는 정상 잔액 방향 기준이다. */
public record LedgerAccountAppResponse(
        long accountId,
        String accountCode,
        String accountName,
        String accountType,
        String normalBalance,
        String currency,
        String ownerType,
        Long ownerId,
        long debitTotal,
        long creditTotal,
        long balance,
        Instant updatedAt
) {
    public static LedgerAccountAppResponse from(AccountBalance a) {
        return new LedgerAccountAppResponse(
                a.account().getId(),
                a.account().getCode(),
                a.account().getName(),
                a.account().getType().name(),
                a.account().getNormalBalance().name(),
                a.account().getCurrency(),
                a.account().getOwnerType(),
                a.account().getOwnerId(),
                a.balance().getDebitTotal(),
                a.balance().getCreditTotal(),
                a.balance().getBalance(),
                a.balance().getUpdatedAt()
        );
    }
}
