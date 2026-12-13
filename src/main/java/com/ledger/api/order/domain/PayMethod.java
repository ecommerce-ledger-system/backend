package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;

/** 결제수단. 예치금은 결제수단이 아니라 주문의 depositAmount 로 따로 적는다. */
public enum PayMethod {
    CARD,
    BANK_TRANSFER,
    MOBILE;

    /** 이름으로 찾는다. 없는 이름이면 {@link InvalidInputException}. */
    public static PayMethod from(String name) {
        return Enums.parse(PayMethod.class, name, "payMethod");
    }
}
