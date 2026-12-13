package com.ledger.api.controller.order.dto;

import com.ledger.api.usecase.order.dto.OrderHistoryAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** 주문 변경 이력 응답 본문. */
@Schema(description = "주문 변경 이력")
public record OrderHistoryWebResponse(
        @Schema(example = "1") long id,
        @Schema(description = "주문 번호", example = "1") long orderNo,
        @Schema(description = "이전 상태. 생성 이력은 null", example = "CREATED", nullable = true) String fromStatus,
        @Schema(example = "PAID") String toStatus,
        @Schema(description = "변경한 회원 id", example = "1") long changedBy,
        @Schema(description = "변경 사유", nullable = true) String reason,
        @Schema(example = "2026-12-13T05:51:09.849454Z") Instant createdAt
) {
    public static OrderHistoryWebResponse from(OrderHistoryAppResponse response) {
        return new OrderHistoryWebResponse(
                response.id(),
                response.orderNo(),
                response.fromStatus(),
                response.toStatus(),
                response.changedBy(),
                response.reason(),
                response.createdAt()
        );
    }
}
