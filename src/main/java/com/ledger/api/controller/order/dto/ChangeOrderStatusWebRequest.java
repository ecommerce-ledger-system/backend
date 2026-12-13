package com.ledger.api.controller.order.dto;

import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 주문 상태 변경 요청 본문. */
@Schema(description = "주문 상태 변경 요청")
public record ChangeOrderStatusWebRequest(
        @Schema(description = "바꿀 상태", example = "PAID",
                allowableValues = {"CREATED", "PAID", "PREPARING", "SHIPPING", "DELIVERED", "CONFIRMED",
                        "CANCELLED", "RETURN_REQUESTED", "RETURNED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "status는 필수입니다.")
        String status,

        @Schema(description = "변경 사유", example = "단순 변심", maxLength = 255)
        @Size(max = 255, message = "reason은 255자를 넘을 수 없습니다.")
        String reason
) {
    public ChangeOrderStatusAppRequest toAppRequest(long orderNo, long memberId) {
        return new ChangeOrderStatusAppRequest(orderNo, memberId, status, reason);
    }
}
