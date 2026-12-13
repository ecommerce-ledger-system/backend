package com.ledger.api.order.application;

import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderHistory;
import com.ledger.api.order.domain.OrderStatus;

/**
 * 상태 변경 결과: 바뀐 주문, 이전 상태, 남긴 이력.
 * 원장 기록처럼 이력을 기준으로 하는 후속 처리가 이력 id 를 쓴다.
 */
public record OrderStatusChange(Order order, OrderStatus from, OrderHistory history) {
}
