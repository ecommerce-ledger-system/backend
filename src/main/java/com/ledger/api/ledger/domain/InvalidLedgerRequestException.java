package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.InvalidInputException;

/** 이벤트에 맞지 않는 원장 기록 요청. 400 으로 번역된다. */
public class InvalidLedgerRequestException extends InvalidInputException {

    public InvalidLedgerRequestException(String message) {
        super(message);
    }
}
