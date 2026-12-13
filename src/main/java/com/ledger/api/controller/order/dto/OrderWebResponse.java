package com.ledger.api.controller.order.dto;

import com.ledger.api.usecase.order.dto.OrderAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 주문 응답 본문. */
@Schema(description = "주문")
public record OrderWebResponse(
        @Schema(description = "주문 번호", example = "1") long no,
        @Schema(example = "1") long buyerId,
        @Schema(example = "2") long sellerId,
        @Schema(example = "CARD") String payMethod,
        @Schema(description = "수수료를 뺀 금액", example = "9000") long amount,
        @Schema(description = "수수료", example = "1000") long fee,
        @Schema(description = "저장 금액 = 예치금 + 결제 총액 = amount + fee", example = "10000") long totalAmount,
        @Schema(description = "예치금 사용 금액", example = "0") long depositAmount,
        @Schema(description = "결제 총액: 결제수단으로 낼 금액 = totalAmount - depositAmount", example = "10000") long paymentAmount,
        @Schema(example = "CREATED") String status,
        @Schema(example = "2026-12-13T05:51:09.849454Z") Instant createdAt,
        @Schema(example = "2026-12-13T05:51:09.849454Z") Instant updatedAt
) {
    public static OrderWebResponse from(OrderAppResponse response) {
        return new OrderWebResponse(
                response.no(),
                response.buyerId(),
                response.sellerId(),
                response.payMethod(),
                response.amount(),
                response.fee(),
                response.totalAmount(),
                response.depositAmount(),
                response.paymentAmount(),
                response.status(),
                response.createdAt(),
                response.updatedAt()
        );
    }
}
