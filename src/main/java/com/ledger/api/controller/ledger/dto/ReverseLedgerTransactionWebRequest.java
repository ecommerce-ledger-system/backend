package com.ledger.api.controller.ledger.dto;

import com.ledger.api.usecase.ledger.dto.ReverseLedgerTransactionAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/** 역분개 요청 본문. 본문 없이 보내도 된다. */
@Schema(description = "역분개 요청")
public record ReverseLedgerTransactionWebRequest(
        @Schema(description = "역분개의 업무상 시각. 없으면 지금. 마감된 기간이면 409",
                example = "2026-12-01T00:00:00+09:00")
        OffsetDateTime effectiveAt,

        @Schema(description = "메모", example = "중복 충전 취소")
        @Size(max = 200, message = "memo는 200자 이하여야 합니다.")
        String memo
) {
    public ReverseLedgerTransactionAppRequest toAppRequest(long transactionId) {
        return new ReverseLedgerTransactionAppRequest(transactionId,
                effectiveAt == null ? null : effectiveAt.toInstant(), memo);
    }
}
