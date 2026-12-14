package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 지금은 이 기간을 마감할 수 없다 (안 끝난 기간, 이미 마감, 앞 기간에 마감 안 된 거래). 409 로 번역된다. */
public class LedgerPeriodCloseRejectedException extends BusinessException {

    public LedgerPeriodCloseRejectedException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
