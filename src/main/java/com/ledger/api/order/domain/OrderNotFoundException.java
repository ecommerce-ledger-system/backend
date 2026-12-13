package com.ledger.api.order.domain;

import com.ledger.api.common.exception.NotFoundException;

/** 없는 주문. 404 로 번역된다. */
public class OrderNotFoundException extends NotFoundException {

    public OrderNotFoundException(Long orderNo) {
        super("주문을 찾을 수 없습니다. no=" + orderNo);
    }
}
