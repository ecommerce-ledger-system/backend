package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.NotFoundException;

/** 원장 거래가 없다. 404 로 번역된다. */
public class LedgerTransactionNotFoundException extends NotFoundException {

    public LedgerTransactionNotFoundException(long transactionId) {
        super("원장 거래를 찾을 수 없습니다. transactionId=" + transactionId);
    }
}
