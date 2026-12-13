package com.ledger.api.usecase.order.impl;

import com.ledger.api.member.application.MemberService;
import com.ledger.api.order.application.OrderService;
import com.ledger.api.order.domain.PayMethod;
import com.ledger.api.order.domain.SellerNotFoundException;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주문 생성 유스케이스 구현. 트랜잭션 경계가 여기에 있다.
 *
 * <p>판매자가 회원인지 확인하는 일(Member)과 주문을 만드는 일(Order)을 조율한다.
 * 두 도메인 서비스는 서로를 모른다.
 */
@Service
public class CreateOrderUseCaseImpl implements CreateOrderUseCase {

    private final MemberService memberService;
    private final OrderService orderService;

    public CreateOrderUseCaseImpl(MemberService memberService, OrderService orderService) {
        this.memberService = memberService;
        this.orderService = orderService;
    }

    @Override
    @Transactional
    public OrderAppResponse create(CreateOrderAppRequest request) {
        PayMethod payMethod = PayMethod.from(request.payMethod());
        if (!memberService.exists(request.sellerId())) {
            throw new SellerNotFoundException(request.sellerId());
        }
        return OrderAppResponse.from(orderService.create(
                request.buyerId(),
                request.sellerId(),
                payMethod,
                request.paymentAmount(),
                request.depositAmount()
        ));
    }
}
