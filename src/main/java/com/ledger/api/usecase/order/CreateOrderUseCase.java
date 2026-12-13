package com.ledger.api.usecase.order;

import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;

/** 주문 생성 유스케이스. */
public interface CreateOrderUseCase {

    OrderAppResponse create(CreateOrderAppRequest request);
}
