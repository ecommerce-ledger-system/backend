package com.ledger.api.controller.member.dto;

import com.ledger.api.usecase.member.dto.MemberAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원가입 응답 본문. 발급된 회원 id만 돌려준다.
 */
@Schema(description = "회원가입 결과")
public record JoinMemberWebResponse(
        @Schema(description = "발급된 회원 id", example = "1") Long id
) {
    public static JoinMemberWebResponse from(MemberAppResponse response) {
        return new JoinMemberWebResponse(response.id());
    }
}
