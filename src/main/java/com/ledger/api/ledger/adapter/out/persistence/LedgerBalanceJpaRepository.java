package com.ledger.api.ledger.adapter.out.persistence;

import java.time.Instant;
import org.springframework.data.jpa.repository.Modifying;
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

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from LedgerBalanceJpaEntity b
            where b.accountId in (select a.id from LedgerAccountJpaEntity a where a.ownerType = :ownerType)
            """)
    int deleteByOwnerType(@Param("ownerType") String ownerType);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update LedgerBalanceJpaEntity b
            set b.debitTotal = 0, b.creditTotal = 0, b.balance = 0, b.version = b.version + 1, b.updatedAt = :now
            """)
    int resetAll(@Param("now") Instant now);
}
