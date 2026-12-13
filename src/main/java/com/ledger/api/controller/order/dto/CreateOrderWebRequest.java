package com.ledger.api.controller.order.dto;

import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * 주문 생성 요청 본문. 구매자는 본문이 아니라 X-Member-Id 헤더로 받는다.
 */
@Schema(description = "주문 생성 요청")
public record CreateOrderWebRequest(
        @Schema(description = "판매자 회원 id", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "sellerId는 필수입니다.")
        @Positive(message = "sellerId는 1 이상이어야 합니다.")
        Long sellerId,

        @Schema(description = "결제수단", example = "CARD", allowableValues = {"CARD", "BANK_TRANSFER", "MOBILE"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "payMethod는 필수입니다.")
        String payMethod,

        @Schema(description = "결제 총액: 결제수단으로 낼 금액 (원). 저장 금액 = depositAmount + totalAmount, 수수료 = 저장 금액의 10%",
                example = "10000", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "totalAmount는 필수입니다.")
        @PositiveOrZero(message = "totalAmount는 0 이상이어야 합니다.")
        Long totalAmount,

        @Schema(description = "회원 예치금으로 낼 금액 (원, 기본 0). 주문할 때 예치금에서 예약하며, 잔액이 모자라면 409", example = "0")
        @PositiveOrZero(message = "depositAmount는 0 이상이어야 합니다.")
        Long depositAmount
) {
    public CreateOrderAppRequest toAppRequest(long buyerId) {
        return new CreateOrderAppRequest(
                buyerId,
                sellerId,
                payMethod,
                totalAmount,
                depositAmount == null ? 0 : depositAmount
        );
    }
}
