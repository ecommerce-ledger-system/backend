package com.ledger.api.order.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/** 현재 상태에서 갈 수 없는 상태로 바꾸려 했다. 409 로 번역된다. */
public class InvalidOrderStatusTransitionException extends BusinessException {

    public InvalidOrderStatusTransitionException(OrderStatus from, OrderStatus to) {
        super(ErrorCode.CONFLICT, "주문 상태를 " + from.name() + " 에서 " + to.name() + " 로 바꿀 수 없습니다.");
    }
}
