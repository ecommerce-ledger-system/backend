package com.ledger.api.member.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/**
 * 이미 가입된 이메일로 다시 가입하려 할 때의 예외. 409(Conflict)로 번역된다.
 */
public class DuplicateEmailException extends BusinessException {

    public DuplicateEmailException() {
        super(ErrorCode.CONFLICT, "이미 가입된 이메일입니다.");
    }

    public DuplicateEmailException(Throwable cause) {
        super(ErrorCode.CONFLICT, "이미 가입된 이메일입니다.", cause);
    }
}
