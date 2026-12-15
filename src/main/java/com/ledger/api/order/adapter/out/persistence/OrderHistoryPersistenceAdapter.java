package com.ledger.api.order.adapter.out.persistence;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.application.port.out.OrderHistoryRepositoryPort;
import com.ledger.api.order.domain.OrderHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/**
 * 아웃바운드 어댑터 — {@link OrderHistoryRepositoryPort} 의 JPA 구현.
 */
@Component
public class OrderHistoryPersistenceAdapter implements OrderHistoryRepositoryPort {

    /** 최신 순. */
    private static final Sort BY_ID_DESC = Sort.by(Sort.Direction.DESC, "id");

    private final OrderHistoryJpaRepository jpaRepository;

    OrderHistoryPersistenceAdapter(OrderHistoryJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public OrderHistory save(OrderHistory history) {
        if (!history.isNew()) {
            throw new IllegalStateException("주문 이력은 수정할 수 없습니다. id=" + history.getId());
        }
        return OrderMapper.toDomain(jpaRepository.save(OrderMapper.toNewEntity(history)));
    }

    @Override
    public PageResult<OrderHistory> findAll(PageQuery pageQuery) {
        Page<OrderHistoryJpaEntity> page =
                jpaRepository.findAll(PageRequest.of(pageQuery.page(), pageQuery.size(), BY_ID_DESC));
        return PageResult.of(
                page.getContent().stream().map(OrderMapper::toDomain).toList(),
                pageQuery.page(),
                pageQuery.size(),
                page.getTotalElements()
        );
    }

    @Override
    public void deleteAll() {
        jpaRepository.deleteAllInBatch();
    }
}
