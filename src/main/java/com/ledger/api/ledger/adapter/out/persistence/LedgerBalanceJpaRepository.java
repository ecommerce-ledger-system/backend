package com.ledger.api.ledger.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface LedgerBalanceJpaRepository extends JpaRepository<LedgerBalanceJpaEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from LedgerBalanceJpaEntity b where b.accountId = :accountId")
    Optional<LedgerBalanceJpaEntity> findForUpdate(@Param("accountId") Long accountId);
}
