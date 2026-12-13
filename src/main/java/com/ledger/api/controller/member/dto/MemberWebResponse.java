package com.ledger.api.controller.member.dto;

import com.ledger.api.usecase.member.dto.MemberAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 회원 응답 본문. 도메인 모델이 아니라 {@link MemberAppResponse} 에서 변환한다.
 */
@Schema(description = "회원")
public record MemberWebResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "user@example.com") String email,
        @Schema(example = "2026-12-13T05:51:09.849454Z") Instant createdAt,
        @Schema(example = "2026-12-13T05:51:09.849454Z") Instant updatedAt
) {
    public static MemberWebResponse from(MemberAppResponse response) {
        return new MemberWebResponse(
                response.id(),
                response.email(),
                response.createdAt(),
                response.updatedAt()
        );
    }
}
