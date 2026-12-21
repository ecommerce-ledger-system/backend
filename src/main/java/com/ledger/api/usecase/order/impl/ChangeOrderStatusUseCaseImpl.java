package com.ledger.api.usecase.order.impl;

import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.order.application.OrderService;
import com.ledger.api.order.application.OrderStatusChange;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.usecase.order.ChangeOrderStatusUseCase;
import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import com.ledger.api.usecase.order.ledger.OrderLedgerPostings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주문 상태 변경 유스케이스 구현. 트랜잭션 경계가 여기에 있다 — 주문 UPDATE, 이력 INSERT 가 함께 커밋되거나 함께 롤백된다.
 *
 * <p>원장 기록(결제완료·취소·구매확정)은 커밋 전에 원장 서비스(ledger-api)에 한 번에 보낸다. 원장이 거절하면 주문 변경도
 * 롤백되고, 원장 기록 뒤 주문 트랜잭션이 롤백되면 기록된 거래는 보상 역분개된다.
 */
@Service
public class ChangeOrderStatusUseCaseImpl implements ChangeOrderStatusUseCase {

    private final OrderService orderService;
    private final LedgerService ledgerService;

    public ChangeOrderStatusUseCaseImpl(OrderService orderService, LedgerService ledgerService) {
        this.orderService = orderService;
        this.ledgerService = ledgerService;
    }

    @Override
    @Transactional
    public OrderAppResponse changeStatus(ChangeOrderStatusAppRequest request) {
        OrderStatusChange change = orderService.changeStatus(
                request.orderNo(),
                request.memberId(),
                OrderStatus.from(request.status()),
                request.reason()
        );
        ledgerService.record(OrderLedgerPostings.forStatusChange(change));
        return OrderAppResponse.from(change.order());
    }
}
