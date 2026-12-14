package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

import java.time.Instant;

/** 마감된 기간으로는 거래를 기록할 수 없다. 거래·분개는 기록되지 않는다. 409 로 번역된다. */
public class LedgerPeriodClosedException extends BusinessException {

    public LedgerPeriodClosedException(Instant effectiveAt, Instant closedThrough) {
        super(ErrorCode.CONFLICT, AccountingPeriod.monthOf(effectiveAt) + " 기간은 마감되어 기록할 수 없습니다. "
                + "(effectiveAt=" + effectiveAt + ", " + closedThrough + " 이전은 마감됨)");
    }
}
