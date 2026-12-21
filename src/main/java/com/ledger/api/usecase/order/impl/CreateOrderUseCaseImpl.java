package com.ledger.api.usecase.order.impl;

import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.order.application.OrderService;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.PayMethod;
import com.ledger.api.order.domain.SellerNotFoundException;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import com.ledger.api.usecase.order.ledger.OrderLedgerPostings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주문 생성 유스케이스 구현. 트랜잭션 경계가 여기에 있다.
 *
 * <p>판매자가 회원인지 확인하는 일(Member), 주문을 만드는 일(Order), 예치금을 예약하는 일(Ledger)을 조율한다.
 * 도메인 서비스들은 서로를 모른다. 예치금 예약은 커밋 전에 원장 서비스(ledger-api)에 기록하므로, 예치금이 모자라
 * 원장이 거절하면 예외로 주문까지 롤백된다. 원장 기록 뒤 주문 트랜잭션이 롤백되면 그 예약은 보상 역분개된다.
 */
@Service
public class CreateOrderUseCaseImpl implements CreateOrderUseCase {

    private final MemberService memberService;
    private final OrderService orderService;
    private final LedgerService ledgerService;

    public CreateOrderUseCaseImpl(MemberService memberService, OrderService orderService, LedgerService ledgerService) {
        this.memberService = memberService;
        this.orderService = orderService;
        this.ledgerService = ledgerService;
    }

    @Override
    @Transactional
    public OrderAppResponse create(CreateOrderAppRequest request) {
        PayMethod payMethod = PayMethod.from(request.payMethod());
        if (!memberService.exists(request.sellerId())) {
            throw new SellerNotFoundException(request.sellerId());
        }
        Order order = orderService.create(
                request.buyerId(),
                request.sellerId(),
                payMethod,
                request.paymentAmount(),
                request.depositAmount()
        );
        OrderLedgerPostings.forCreation(order).ifPresent(event -> ledgerService.record(java.util.List.of(event)));
        return OrderAppResponse.from(order);
    }
}
