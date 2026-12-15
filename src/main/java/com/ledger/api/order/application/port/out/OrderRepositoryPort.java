package com.ledger.api.order.application.port.out;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.domain.Order;

import java.util.Optional;

/**
 * 아웃바운드 포트 — 주문 저장소에 요구하는 계약. 애플리케이션이 정의하고 영속성 어댑터가 구현한다.
 */
public interface OrderRepositoryPort {

    /**
     * 새 주문이면 INSERT, 저장된 주문이면 바뀐 상태를 UPDATE 하고 최신 상태를 돌려준다.
     *
     * @throws com.ledger.api.order.domain.OrderConcurrentModificationException 다른 요청이 먼저 주문을 바꾼 경우
     */
    Order save(Order order);

    Optional<Order> findById(Long orderNo);

    /** 최근 주문 순(주문 번호 내림차순)으로 조회한다. */
    PageResult<Order> findAll(PageQuery pageQuery);

    /** 모든 주문을 지운다. 데모 데이터 초기화에만 쓴다. */
    void deleteAll();
}
