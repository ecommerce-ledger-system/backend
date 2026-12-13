package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;

/** 구매자와 판매자가 같다. 400 으로 번역된다. */
public class SelfOrderNotAllowedException extends InvalidInputException {

    public SelfOrderNotAllowedException() {
        super("자기 자신에게 주문할 수 없습니다.");
    }
}
