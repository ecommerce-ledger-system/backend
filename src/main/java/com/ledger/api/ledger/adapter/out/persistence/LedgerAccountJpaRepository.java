package com.ledger.api.ledger.adapter.out.persistence;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface LedgerAccountJpaRepository extends JpaRepository<LedgerAccountJpaEntity, Long> {

    Optional<LedgerAccountJpaEntity> findByCode(String code);

    Optional<LedgerAccountJpaEntity> findByOwnerTypeAndOwnerId(String ownerType, Long ownerId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from LedgerAccountJpaEntity a where a.ownerType = :ownerType")
    int deleteByOwnerType(@Param("ownerType") String ownerType);
}
