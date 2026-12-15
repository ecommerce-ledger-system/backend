package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/** 기간 시산표. */
@Schema(description = "기간 시산표")
public record PeriodTrialBalanceWebResponse(
        @Schema(example = "2026-11") String period,
        @Schema(description = "기간 시작 (포함)", example = "2026-10-31T15:00:00Z") Instant startAt,
        @Schema(description = "기간 끝 (미포함)", example = "2026-11-30T15:00:00Z") Instant endAt,
        @Schema(description = "마감된 기간이면 true. 더는 이 기간으로 기록할 수 없다") boolean closed,
        @Schema(description = "마감한 시각. 마감 전이거나, 마감된 기간 사이의 거래 없는 달이면 null") Instant closedAt,
        @Schema(description = "당기순이익 (마감 분개 전 수익 - 비용). 음수면 순손실", example = "1500") long netIncome,
        @Schema(description = "기초 잔액이나 이 기간 분개가 있는 계정만. 시스템 계정 먼저, 코드 순")
        List<PeriodAccountBalanceWebResponse> accounts
) {
    public static PeriodTrialBalanceWebResponse from(PeriodTrialBalanceAppResponse r) {
        return new PeriodTrialBalanceWebResponse(r.period(), r.startAt(), r.endAt(), r.closed(), r.closedAt(), r.netIncome(),
                r.accounts().stream().map(PeriodAccountBalanceWebResponse::from).toList());
    }
}
