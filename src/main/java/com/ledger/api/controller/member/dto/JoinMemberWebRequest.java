package com.ledger.api.controller.member.dto;

import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청 본문. 웹 계층 밖으로 나가지 않고 {@link JoinMemberAppRequest} 로 변환된다.
 */
@Schema(description = "회원가입 요청")
public record JoinMemberWebRequest(
        @Schema(description = "이메일", example = "user@example.com", maxLength = 255,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "email은 필수입니다.")
        @Email(message = "email 형식이 올바르지 않습니다.")
        @Size(max = 255, message = "email은 255자를 넘을 수 없습니다.")
        String email
) {
    public JoinMemberAppRequest toAppRequest() {
        return new JoinMemberAppRequest(email);
    }
}
