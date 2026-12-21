package com.ledger.api.ledger.adapter.out.persistence;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

interface LedgerCompensationJpaRepository extends JpaRepository<LedgerCompensationJpaEntity, Long> {

    @Query("select c from LedgerCompensationJpaEntity c where c.doneAt is null and c.attempts < :maxAttempts order by c.id")
    List<LedgerCompensationJpaEntity> findRetryable(@Param("maxAttempts") int maxAttempts, Pageable pageable);
}
