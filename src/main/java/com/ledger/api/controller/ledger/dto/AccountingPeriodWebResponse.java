package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.AccountingPeriodAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 마감한 회계 기간. */
@Schema(description = "마감한 회계 기간 (한국 시간 기준 한 달, [startAt, endAt))")
public record AccountingPeriodWebResponse(
        @Schema(example = "2026-11") String period,
        @Schema(description = "기간 시작 (포함)", example = "2026-10-31T15:00:00Z") Instant startAt,
        @Schema(description = "기간 끝 (미포함)", example = "2026-11-30T15:00:00Z") Instant endAt,
        @Schema(description = "마감한 시각") Instant closedAt
) {
    public static AccountingPeriodWebResponse from(AccountingPeriodAppResponse r) {
        return new AccountingPeriodWebResponse(r.period(), r.startAt(), r.endAt(), r.closedAt());
    }
}
