package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.LedgerEventType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface LedgerTransactionJpaRepository extends JpaRepository<LedgerTransactionJpaEntity, Long> {

    Optional<LedgerTransactionJpaEntity> findByEventTypeAndEventId(LedgerEventType eventType, String eventId);

    @Query(value = """
            select t from LedgerTransactionJpaEntity t
            where (:referenceId is null or t.referenceId = :referenceId)
              and (:eventType is null or t.eventType = :eventType)
            order by t.id desc""",
            countQuery = """
            select count(t) from LedgerTransactionJpaEntity t
            where (:referenceId is null or t.referenceId = :referenceId)
              and (:eventType is null or t.eventType = :eventType)""")
    Page<LedgerTransactionJpaEntity> search(@Param("referenceId") String referenceId,
                                            @Param("eventType") LedgerEventType eventType,
                                            Pageable pageable);

    Optional<LedgerTransactionJpaEntity> findFirstByEffectiveAtGreaterThanEqualAndEffectiveAtLessThanOrderByEffectiveAtAsc(
            Instant from, Instant to);

    Optional<LedgerTransactionJpaEntity> findFirstByEffectiveAtLessThanOrderByEffectiveAtAsc(Instant to);
}
