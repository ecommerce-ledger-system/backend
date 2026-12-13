package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 회원 예치금보다 많이 쓰려 했다. 거래·분개는 기록되지 않는다. 409 로 번역된다. */
public class InsufficientDepositException extends BusinessException {

    public InsufficientDepositException(long memberId, long balance, long required) {
        super(ErrorCode.CONFLICT, "예치금 잔액이 부족합니다. (회원 #" + memberId + ", 잔액 " + balance + "원, 사용 " + required + "원)");
    }
}
