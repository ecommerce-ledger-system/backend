package com.ledger.api.order.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 주문 당사자가 아니거나, 당사자라도 그 일을 할 수 없는 입장이다. 403 으로 번역된다. */
public class OrderAccessDeniedException extends BusinessException {

    public OrderAccessDeniedException() {
        this("주문에 접근할 권한이 없습니다.");
    }

    public OrderAccessDeniedException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }
}
