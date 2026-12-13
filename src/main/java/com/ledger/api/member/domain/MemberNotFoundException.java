package com.ledger.api.member.domain;

import com.ledger.api.common.exception.NotFoundException;

/**
 * Member 도메인 고유의 "없음" 예외. 공통 타입을 상속하므로 웹 계층은 이 클래스를 알 필요가 없다.
 */
public class MemberNotFoundException extends NotFoundException {

    public MemberNotFoundException(Long id) {
        super("회원을 찾을 수 없습니다. id=" + id);
    }
}
