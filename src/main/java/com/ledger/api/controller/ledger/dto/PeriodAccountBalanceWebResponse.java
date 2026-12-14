package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.PeriodAccountBalanceAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/** 기간 시산표의 계정 한 줄. */
@Schema(description = "기간 시산표의 계정 한 줄. 잔액은 정상 잔액 방향 기준 (DEBIT 계정 = 차변 - 대변, CREDIT 계정 = 대변 - 차변)")
public record PeriodAccountBalanceWebResponse(
        @Schema(example = "1") long accountId,
        @Schema(example = "1100") String accountCode,
        @Schema(example = "보통예금") String accountName,
        @Schema(example = "ASSET") String accountType,
        @Schema(example = "DEBIT") String normalBalance,
        @Schema(description = "회원 계정이면 MEMBER, 시스템 계정이면 null") String ownerType,
        Long ownerId,
        @Schema(description = "기초 잔액 (직전 기간 기말 잔액)", example = "50000") long openingBalance,
        @Schema(description = "이 기간 차변 합 (결산 정리 분개·마감 분개 포함)", example = "12000") long periodDebit,
        @Schema(description = "이 기간 대변 합 (결산 정리 분개·마감 분개 포함)", example = "2000") long periodCredit,
        @Schema(description = "그중 결산 정리 분개 차변 합", example = "0") long adjustingDebit,
        @Schema(description = "그중 결산 정리 분개 대변 합", example = "0") long adjustingCredit,
        @Schema(description = "그중 마감 분개 차변 합 (손익 계정 → 이익잉여금)", example = "0") long closingDebit,
        @Schema(description = "그중 마감 분개 대변 합", example = "0") long closingCredit,
        @Schema(description = "결산 정리 분개와 마감 분개를 뺀 기말 잔액 (수정 전 시산표)", example = "60000") long unadjustedClosingBalance,
        @Schema(description = "마감 분개 전 기말 잔액 (수정 후 시산표). 손익 계정은 이 기간 손익", example = "60000") long preClosingBalance,
        @Schema(description = "기말 잔액 (마감 분개 후). 마감한 기간의 손익 계정은 0", example = "60000") long closingBalance
) {
    public static PeriodAccountBalanceWebResponse from(PeriodAccountBalanceAppResponse r) {
        return new PeriodAccountBalanceWebResponse(r.accountId(), r.accountCode(), r.accountName(), r.accountType(),
                r.normalBalance(), r.ownerType(), r.ownerId(), r.openingBalance(), r.periodDebit(), r.periodCredit(),
                r.adjustingDebit(), r.adjustingCredit(), r.closingDebit(), r.closingCredit(), r.unadjustedClosingBalance(),
                r.preClosingBalance(), r.closingBalance());
    }
}
