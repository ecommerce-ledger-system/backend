package com.ledger.api.usecase.order;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.usecase.order.dto.OrderAppResponse;
import com.ledger.api.usecase.order.dto.OrderHistoryAppResponse;

/** 관리자용 주문 조회 유스케이스. */
public interface ReadOrderUseCase {

    /** 전체 주문, 최근 주문 순. */
    PageResult<OrderAppResponse> readAll(PageQuery pageQuery);

    /** 전체 주문 변경 이력, 최신 순. */
    PageResult<OrderHistoryAppResponse> readAllHistories(PageQuery pageQuery);
}
