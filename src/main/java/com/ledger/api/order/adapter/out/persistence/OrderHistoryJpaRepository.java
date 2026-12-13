package com.ledger.api.order.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface OrderHistoryJpaRepository extends JpaRepository<OrderHistoryJpaEntity, Long> {
}
