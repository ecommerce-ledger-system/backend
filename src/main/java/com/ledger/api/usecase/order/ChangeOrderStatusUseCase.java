package com.ledger.api.usecase.order;

import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.OrderAppResponse;

/** 주문 상태 변경 유스케이스. */
public interface ChangeOrderStatusUseCase {

    OrderAppResponse changeStatus(ChangeOrderStatusAppRequest request);
}
