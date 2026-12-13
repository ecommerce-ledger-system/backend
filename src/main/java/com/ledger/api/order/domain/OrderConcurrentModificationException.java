package com.ledger.api.order.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 다른 요청이 먼저 주문을 바꿨다 (낙관적 락 충돌). 409 로 번역된다. */
public class OrderConcurrentModificationException extends BusinessException {

    public OrderConcurrentModificationException(Long orderNo, Throwable cause) {
        super(ErrorCode.CONFLICT, "다른 요청이 먼저 주문을 변경했습니다. 다시 조회한 뒤 시도해 주세요. no=" + orderNo, cause);
    }
}
