package com.ledger.api.order.application.port.out;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.domain.OrderHistory;

/**
 * 아웃바운드 포트 — 주문 변경 이력 저장소. 이력은 INSERT 만 한다.
 */
public interface OrderHistoryRepositoryPort {

    /** 새 이력을 저장하고 식별자가 채워진 이력을 돌려준다. */
    OrderHistory save(OrderHistory history);

    /** 전체 이력을 최신 순(id 내림차순)으로 조회한다. */
    PageResult<OrderHistory> findAll(PageQuery pageQuery);

    /** 모든 주문 변경 이력을 지운다. 데모 데이터 초기화에만 쓴다. */
    void deleteAll();
}
