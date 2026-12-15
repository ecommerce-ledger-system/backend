package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/**
 * 지금은 이 기간을 마감하거나 마감 취소할 수 없다 (안 끝난 기간, 이미 마감, 앞 기간에 마감 안 된 거래,
 * 마감되지 않은 기간의 취소, 가장 최근 마감 기간이 아닌 기간의 취소). 409 로 번역된다.
 */
public class LedgerPeriodCloseRejectedException extends BusinessException {

    public LedgerPeriodCloseRejectedException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
