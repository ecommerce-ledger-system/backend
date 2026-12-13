package com.ledger.api.controller.order.dto;

import com.ledger.api.usecase.order.dto.OrderAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/** 주문 생성 응답 본문. */
@Schema(description = "주문 생성 결과")
public record CreateOrderWebResponse(
        @Schema(description = "주문 번호", example = "1") long orderNo,
        @Schema(description = "저장 금액 = 예치금 + 결제 총액 = amount + fee", example = "10000") long totalAmount,
        @Schema(description = "수수료를 뺀 금액", example = "9000") long amount,
        @Schema(description = "수수료", example = "1000") long fee,
        @Schema(description = "예치금 사용 금액", example = "0") long depositAmount,
        @Schema(description = "결제 총액: 결제수단으로 낼 금액 = totalAmount - depositAmount", example = "10000") long paymentAmount
) {
    public static CreateOrderWebResponse from(OrderAppResponse response) {
        return new CreateOrderWebResponse(
                response.no(),
                response.totalAmount(),
                response.amount(),
                response.fee(),
                response.depositAmount(),
                response.paymentAmount()
        );
    }
}
