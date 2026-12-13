package com.ledger.api.order.domain;

/** 주문에 대해 요청한 회원의 입장. 상태 전이 권한을 정할 때 쓴다. */
public enum OrderActor {
    BUYER,
    SELLER
}
