package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;

/** 결제 금액·예치금이 규칙에 맞지 않는다. 400 으로 번역된다. */
public class InvalidOrderAmountException extends InvalidInputException {

    public InvalidOrderAmountException(long paymentAmount, long depositAmount) {
        super("결제 총액과 예치금은 0 이상이고, 합(저장 금액)은 1원 이상이어야 합니다. (totalAmount="
                + paymentAmount + ", depositAmount=" + depositAmount + ")");
    }
}
