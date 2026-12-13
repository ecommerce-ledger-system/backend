package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.AccountEntryAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 계정별 원장 한 줄. */
@Schema(description = "계정별 원장 한 줄")
public record AccountEntryWebResponse(
        @Schema(example = "1") long entryId,
        @Schema(example = "1") long transactionId,
        @Schema(example = "DEPOSIT_CHARGED") String eventType,
        @Schema(example = "member:1") String referenceId,
        Instant effectiveAt,
        @Schema(example = "CREDIT") String direction,
        @Schema(example = "10000") long amount,
        Instant createdAt
) {
    public static AccountEntryWebResponse from(AccountEntryAppResponse r) {
        return new AccountEntryWebResponse(r.entryId(), r.transactionId(), r.eventType(), r.referenceId(),
                r.effectiveAt(), r.direction(), r.amount(), r.createdAt());
    }
}
