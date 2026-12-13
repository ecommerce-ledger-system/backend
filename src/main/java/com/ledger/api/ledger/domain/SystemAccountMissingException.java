package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 분개 규칙이 쓰는 시스템 계정이나 잔액이 저장소에 없다 (초기화 오류). 500 으로 번역된다. */
public class SystemAccountMissingException extends BusinessException {

    public SystemAccountMissingException(String what) {
        super(ErrorCode.INTERNAL_ERROR, "원장 계정이 준비되지 않았습니다: " + what);
    }
}
