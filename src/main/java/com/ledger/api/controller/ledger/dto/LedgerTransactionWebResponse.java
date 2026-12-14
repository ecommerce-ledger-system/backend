package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.LedgerTransactionAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/** 원장 거래와 분개. */
@Schema(description = "원장 거래")
public record LedgerTransactionWebResponse(
        @Schema(example = "1") long transactionId,
        @Schema(example = "DEPOSIT_CHARGED") String eventType,
        @Schema(example = "deposit_charge:3f1c") String eventId,
        @Schema(example = "member:1") String referenceId,
        @Schema(description = "업무상 발생 시각") Instant effectiveAt,
        @Schema(description = "원장에 기록한 시각") Instant recordedAt,
        @Schema(description = "메모 (없으면 null)") String memo,
        @Schema(description = "역분개(REVERSAL)면 원 거래 id, 아니면 null") Long reversalOf,
        List<LedgerEntryWebResponse> entries
) {
    public static LedgerTransactionWebResponse from(LedgerTransactionAppResponse r) {
        return new LedgerTransactionWebResponse(r.transactionId(), r.eventType(), r.eventId(), r.referenceId(),
                r.effectiveAt(), r.recordedAt(), r.memo(), r.reversalOf(),
                r.entries().stream().map(LedgerEntryWebResponse::from).toList());
    }
}
