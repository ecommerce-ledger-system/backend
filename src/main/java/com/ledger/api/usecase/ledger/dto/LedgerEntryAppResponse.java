package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerEntry;

import java.time.Instant;

/** 분개 한 줄 (계정 코드·이름 포함) */
public record LedgerEntryAppResponse(
        long entryId,
        long transactionId,
        long accountId,
        String accountCode,
        String accountName,
        String direction,
        long amount,
        Instant createdAt
) {
    public static LedgerEntryAppResponse from(LedgerEntry entry, LedgerAccount account) {
        return new LedgerEntryAppResponse(entry.getId(), entry.getTransactionId(), entry.getAccountId(),
                account.getCode(), account.getName(), entry.getDirection().name(), entry.getAmount(),
                entry.getCreatedAt());
    }
}
