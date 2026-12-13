package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;

/**
 * 주문하려는 판매자가 회원이 아니다. 요청 본문의 값이 잘못된 것이므로 404 가 아니라 400 으로 번역된다.
 * 판매자 확인은 회원 도메인의 일이라 주문 생성 유스케이스가 이 예외를 던진다.
 */
public class SellerNotFoundException extends InvalidInputException {

    public SellerNotFoundException(long sellerId) {
        super("판매자를 찾을 수 없습니다. id=" + sellerId);
    }
}
