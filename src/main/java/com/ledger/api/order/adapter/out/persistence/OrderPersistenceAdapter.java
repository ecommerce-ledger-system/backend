package com.ledger.api.order.adapter.out.persistence;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.application.port.out.OrderRepositoryPort;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderConcurrentModificationException;
import com.ledger.api.order.domain.OrderNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

/**
 * 아웃바운드 어댑터 — {@link OrderRepositoryPort} 의 JPA 구현.
 */
@Component
public class OrderPersistenceAdapter implements OrderRepositoryPort {

    /** 최근 주문 순. */
    private static final Sort BY_NO_DESC = Sort.by(Sort.Direction.DESC, "no");

    private final OrderJpaRepository jpaRepository;

    OrderPersistenceAdapter(OrderJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Order save(Order order) {
        if (order.isNew()) {
            return OrderMapper.toDomain(jpaRepository.saveAndFlush(OrderMapper.toNewEntity(order)));
        }
        OrderJpaEntity entity = jpaRepository.findById(order.getNo())
                .orElseThrow(() -> new OrderNotFoundException(order.getNo()));
        // 도메인이 읽은 뒤 다른 트랜잭션이 이미 커밋했다면 버전이 다르다.
        if (!Objects.equals(entity.getVersion(), order.getVersion())) {
            throw new OrderConcurrentModificationException(order.getNo(), null);
        }
        entity.changeStatus(order.getStatus(), order.getUpdatedAt());
        try {
            // 버전 충돌을 커밋 전에, 이 자리에서 드러내기 위해 즉시 flush 한다.
            return OrderMapper.toDomain(jpaRepository.saveAndFlush(entity));
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new OrderConcurrentModificationException(order.getNo(), e);
        }
    }

    @Override
    public Optional<Order> findById(Long orderNo) {
        return jpaRepository.findById(orderNo).map(OrderMapper::toDomain);
    }

    @Override
    public PageResult<Order> findAll(PageQuery pageQuery) {
        Page<OrderJpaEntity> page =
                jpaRepository.findAll(PageRequest.of(pageQuery.page(), pageQuery.size(), BY_NO_DESC));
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
