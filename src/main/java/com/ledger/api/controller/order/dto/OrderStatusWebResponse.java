package com.ledger.api.controller.order.dto;

import com.ledger.api.usecase.order.dto.OrderAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/** 주문 상태 변경 응답 본문. */
@Schema(description = "주문 상태 변경 결과")
public record OrderStatusWebResponse(
        @Schema(description = "주문 번호", example = "1") long orderNo,
        @Schema(description = "바뀐 상태", example = "PAID") String status
) {
    public static OrderStatusWebResponse from(OrderAppResponse response) {
        return new OrderStatusWebResponse(response.no(), response.status());
    }
}
