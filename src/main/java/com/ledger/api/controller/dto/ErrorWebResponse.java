package com.ledger.api.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 에러 응답 스키마. OpenAPI 문서에 노출하는 용도이고, 실제 직렬화는 {@code common.web.ErrorResponse} 가 한다.
 */
@Schema(name = "ErrorResponse", description = "에러 응답")
public record ErrorWebResponse(
        @Schema(example = "2026-12-13T05:51:09.986249Z") String timestamp,
        @Schema(example = "404") int status,
        @Schema(example = "Not Found") String error,
        @Schema(example = "회원을 찾을 수 없습니다. id=99999") String message,
        @Schema(description = "검증 실패 시에만 포함") Object fieldErrors
) {
}
