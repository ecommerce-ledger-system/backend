package com.ledger.api.usecase.demo;

import com.ledger.api.usecase.demo.dto.DemoDataAppResponse;

/** 개발·시연용 데모 데이터 생성과 전체 초기화. */
public interface DemoDataUseCase {

    /**
     * 지난달 1일부터 지금까지의 데모 데이터를 만든다. 기간 마감은 하지 않는다.
     *
     * @throws com.ledger.api.common.exception.ConflictException 이미 데이터가 있거나 생성·삭제가 진행 중인 경우
     */
    DemoDataAppResponse generate();

    /**
     * 모든 업무 데이터(회원, 주문·이력, 원장 거래·분개, 회원 예치금 계정, 마감 기간)를 지우고 시스템 계정 잔액을 0 으로 되돌린다.
     * 데모 데이터만이 아니라 API 로 넣은 데이터도 함께 지운다.
     *
     * @throws com.ledger.api.common.exception.ConflictException 생성·삭제가 진행 중인 경우
     */
    void deleteAll();
}
