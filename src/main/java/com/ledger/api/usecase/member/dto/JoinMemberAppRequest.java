package com.ledger.api.usecase.member.dto;

/**
 * 회원가입 유스케이스 입력. HTTP/JSON에도, 영속성에도 의존하지 않는다.
 */
public record JoinMemberAppRequest(String email) {
}
