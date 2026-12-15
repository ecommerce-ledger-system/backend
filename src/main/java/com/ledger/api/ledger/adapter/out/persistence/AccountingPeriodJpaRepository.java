package com.ledger.api.ledger.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface AccountingPeriodJpaRepository extends JpaRepository<AccountingPeriodJpaEntity, Long> {

    Optional<AccountingPeriodJpaEntity> findByCode(String code);

    Optional<AccountingPeriodJpaEntity> findFirstByOrderByEndAtDesc();

    Optional<AccountingPeriodJpaEntity> findFirstByEndAtLessThanEqualOrderByEndAtDesc(Instant at);

    List<AccountingPeriodJpaEntity> findAllByOrderByStartAtDesc();
}
