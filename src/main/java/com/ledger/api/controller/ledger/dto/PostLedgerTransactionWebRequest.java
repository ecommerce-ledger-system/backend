package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/** 원장 직접 기록 요청 본문 (예치금 충전, 결산 정리 분개). */
@Schema(description = "원장 기록 요청")
public record PostLedgerTransactionWebRequest(
        @Schema(description = "이벤트 종류", example = "DEPOSIT_CHARGED", allowableValues = {"DEPOSIT_CHARGED", "ADJUSTING_ENTRY",
                "CREDIT_CARD_SETTLEMENT_RECEIVED", "BANK_TRANSFER_SETTLEMENT_RECEIVED", "MOBILE_SETTLEMENT_RECEIVED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "eventType은 필수입니다.")
        String eventType,

        @Schema(description = "이벤트 id. 같은 (eventType, eventId) 는 한 번만 기록된다", example = "deposit_charge:3f1c",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "eventId는 필수입니다.")
        @Size(max = 100, message = "eventId는 100자 이하여야 합니다.")
        String eventId,

        @Schema(description = "업무 대상", example = "member:1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "referenceId는 필수입니다.")
        @Size(max = 100, message = "referenceId는 100자 이하여야 합니다.")
        String referenceId,

        @Schema(description = "업무상 발생 시각", example = "2026-12-13T10:00:00+09:00", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "effectiveAt은 필수입니다.")
        OffsetDateTime effectiveAt,

        @Schema(description = "금액 (원). 정산 입금은 정산 대상 결제 금액 합 (수수료를 빼기 전)", example = "10000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "amount는 필수입니다.")
        @Positive(message = "amount는 0보다 커야 합니다.")
        Long amount,

        @Schema(description = "충전 회원 id. DEPOSIT_CHARGED 에 필요", example = "1")
        Long memberId,

        @Schema(description = "결산 정리 분개 종류. ADJUSTING_ENTRY 에 필요", example = "ACCRUED_EXPENSE",
                allowableValues = {"ACCRUED_REVENUE", "ACCRUED_EXPENSE", "PREPAID_EXPENSE", "UNEARNED_REVENUE", "BAD_DEBT_ALLOWANCE"})
        String adjustmentType,

        @Schema(description = "메모 (결산 정리 분개 등)", example = "12월 PG 수수료 미지급분")
        @Size(max = 200, message = "memo는 200자 이하여야 합니다.")
        String memo,

        @Schema(description = "true 면 다음 달 1일 00:00(한국 시간)자 역분개(REVERSAL)도 함께 기록한다. "
                + "ADJUSTING_ENTRY 에만 쓸 수 있다 (주로 ACCRUED_REVENUE, ACCRUED_EXPENSE). 기본 false",
                example = "false")
        Boolean autoReverse,

        @Schema(description = "PG 수수료 (원). *_SETTLEMENT_RECEIVED 에 필요 (없으면 0). 실제 입금액은 amount - fee",
                example = "300")
        Long fee
) {
    public PostLedgerTransactionAppRequest toAppRequest() {
        return new PostLedgerTransactionAppRequest(eventType, eventId, referenceId, effectiveAt.toInstant(), amount,
                memberId, adjustmentType, memo, Boolean.TRUE.equals(autoReverse), fee);
    }
}
