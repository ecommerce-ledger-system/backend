package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.LedgerAccountAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 계정과 잔액. */
@Schema(description = "계정과 잔액")
public record LedgerAccountWebResponse(
        @Schema(example = "1") long accountId,
        @Schema(example = "10001") String accountCode,
        @Schema(example = "회원 예치금 (회원 #1)") String accountName,
        @Schema(example = "LIABILITY") String accountType,
        @Schema(example = "CREDIT") String normalBalance,
        @Schema(example = "KRW") String currency,
        @Schema(description = "회원 계정이면 MEMBER, 시스템 계정이면 null", example = "MEMBER") String ownerType,
        @Schema(example = "1") Long ownerId,
        @Schema(example = "0") long debitTotal,
        @Schema(example = "10000") long creditTotal,
        @Schema(description = "정상 잔액 방향 기준 잔액 (DEBIT 계정 = 차변 - 대변, CREDIT 계정 = 대변 - 차변)", example = "10000")
        long balance,
        @Schema(description = "마지막 전기 시각") Instant updatedAt
) {
    public static LedgerAccountWebResponse from(LedgerAccountAppResponse r) {
        return new LedgerAccountWebResponse(r.accountId(), r.accountCode(), r.accountName(), r.accountType(),
                r.normalBalance(), r.currency(), r.ownerType(), r.ownerId(), r.debitTotal(), r.creditTotal(),
                r.balance(), r.updatedAt());
    }
}
