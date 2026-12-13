package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.NotFoundException;

/** 회원 계정이 아직 없다. 404 로 번역된다. */
public class MemberAccountNotFoundException extends NotFoundException {

    public MemberAccountNotFoundException(long memberId) {
        super("회원 계정을 찾을 수 없습니다. memberId=" + memberId);
    }
}
