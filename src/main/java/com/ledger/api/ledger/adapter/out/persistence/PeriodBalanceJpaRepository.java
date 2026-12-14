package com.ledger.api.ledger.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface PeriodBalanceJpaRepository extends JpaRepository<PeriodBalanceJpaEntity, PeriodBalanceJpaEntity.Key> {

    List<PeriodBalanceJpaEntity> findByPeriodIdOrderByAccountIdAsc(Long periodId);
}
