package com.ledger.api.usecase.order.impl;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.application.OrderService;
import com.ledger.api.usecase.order.ReadOrderUseCase;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import com.ledger.api.usecase.order.dto.OrderHistoryAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자용 주문 조회 유스케이스 구현. 트랜잭션 경계가 여기에 있다(읽기 전용). */
@Service
@Transactional(readOnly = true)
public class ReadOrderUseCaseImpl implements ReadOrderUseCase {

    private final OrderService orderService;

    public ReadOrderUseCaseImpl(OrderService orderService) {
        this.orderService = orderService;
    }

    @Override
    public PageResult<OrderAppResponse> readAll(PageQuery pageQuery) {
        return orderService.findAll(pageQuery).map(OrderAppResponse::from);
    }

    @Override
    public PageResult<OrderHistoryAppResponse> readAllHistories(PageQuery pageQuery) {
        return orderService.findAllHistories(pageQuery).map(OrderHistoryAppResponse::from);
    }
}
