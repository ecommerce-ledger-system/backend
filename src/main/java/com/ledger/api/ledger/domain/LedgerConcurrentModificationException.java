package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 같은 이벤트나 같은 회원 계정이 동시에 기록되어 이번 요청이 졌다. 다시 보내면 된다. 409 로 번역된다. */
public class LedgerConcurrentModificationException extends BusinessException {

    public LedgerConcurrentModificationException(String what, Throwable cause) {
        super(ErrorCode.CONFLICT, "동시에 같은 원장 기록이 들어왔습니다. 다시 시도하세요. (" + what + ")", cause);
    }
}
