package com.ledger.api.usecase.order.impl;

import com.ledger.api.order.application.OrderService;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.usecase.order.ChangeOrderStatusUseCase;
import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주문 상태 변경 유스케이스 구현. 트랜잭션 경계가 여기에 있다 — 주문 UPDATE 와 이력 INSERT 가 함께 커밋된다.
 */
@Service
public class ChangeOrderStatusUseCaseImpl implements ChangeOrderStatusUseCase {

    private final OrderService orderService;

    public ChangeOrderStatusUseCaseImpl(OrderService orderService) {
        this.orderService = orderService;
    }

    @Override
    @Transactional
    public OrderAppResponse changeStatus(ChangeOrderStatusAppRequest request) {
        return OrderAppResponse.from(orderService.changeStatus(
                request.orderNo(),
                request.memberId(),
                OrderStatus.from(request.status()),
                request.reason()
        ));
    }
}
