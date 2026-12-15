package com.ledger.api.common.exception;

/** 지금 상태에서는 요청을 처리할 수 없다 (409). */
public class ConflictException extends BusinessException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
