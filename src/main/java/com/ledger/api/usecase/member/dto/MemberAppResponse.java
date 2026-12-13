package com.ledger.api.usecase.member.dto;

import com.ledger.api.member.domain.Member;

import java.time.Instant;

/**
 * 회원 유스케이스 출력. 도메인 모델 {@link Member} 는 이 타입에서 멈추고 웹 계층까지 넘어가지 않는다.
 */
public record MemberAppResponse(
        Long id,
        String email,
        Instant createdAt,
        Instant updatedAt
) {
    public static MemberAppResponse from(Member member) {
        return new MemberAppResponse(
                member.getId(),
                member.getEmail(),
                member.getCreatedAt(),
                member.getUpdatedAt()
        );
    }
}
