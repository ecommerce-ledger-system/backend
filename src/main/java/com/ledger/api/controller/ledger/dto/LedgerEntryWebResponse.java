package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.LedgerEntryAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 분개 한 줄. */
@Schema(description = "분개")
public record LedgerEntryWebResponse(
        @Schema(example = "1") long entryId,
        @Schema(example = "1") long transactionId,
        @Schema(example = "1") long accountId,
        @Schema(example = "1100") String accountCode,
        @Schema(example = "보통예금") String accountName,
        @Schema(example = "DEBIT", allowableValues = {"DEBIT", "CREDIT"}) String direction,
        @Schema(example = "10000") long amount,
        Instant createdAt
) {
    public static LedgerEntryWebResponse from(LedgerEntryAppResponse r) {
        return new LedgerEntryWebResponse(r.entryId(), r.transactionId(), r.accountId(), r.accountCode(),
                r.accountName(), r.direction(), r.amount(), r.createdAt());
    }
}
