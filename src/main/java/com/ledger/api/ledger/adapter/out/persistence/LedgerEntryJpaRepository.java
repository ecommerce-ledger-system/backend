package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.AccountEntryLine;
import com.ledger.api.ledger.domain.LedgerEventType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryJpaEntity, Long> {

    List<LedgerEntryJpaEntity> findByTransactionIdInOrderByIdAsc(Collection<Long> transactionIds);

    @Query(value = """
            select new com.ledger.api.ledger.domain.AccountEntryLine(
                e.id, e.transactionId, t.eventType, t.referenceId, t.effectiveAt, e.direction, e.amount, e.createdAt)
            from LedgerEntryJpaEntity e join LedgerTransactionJpaEntity t on t.id = e.transactionId
            where e.accountId = :accountId
            order by e.id desc""",
            countQuery = "select count(e) from LedgerEntryJpaEntity e where e.accountId = :accountId")
    Page<AccountEntryLine> findLinesOfAccount(@Param("accountId") Long accountId, Pageable pageable);

    /** 이 이벤트와 그 역분개의 분개: [account_id, direction, sum(amount)] */
    @Query("""
            select e.accountId, e.direction, sum(e.amount)
            from LedgerEntryJpaEntity e join LedgerTransactionJpaEntity t on t.id = e.transactionId
                 left join LedgerTransactionJpaEntity o on o.id = t.reversalOf
            where t.eventType = :eventType or o.eventType = :eventType
            group by e.accountId, e.direction""")
    List<Object[]> sumByAccountAndDirection(@Param("eventType") LedgerEventType eventType);

    /** effectiveAt 이 [from, to) 인 거래의 분개: [account_id, direction, event_type, 역분개한 원 거래 event_type, sum(amount)] */
    @Query("""
            select e.accountId, e.direction, t.eventType, o.eventType, sum(e.amount)
            from LedgerEntryJpaEntity e join LedgerTransactionJpaEntity t on t.id = e.transactionId
                 left join LedgerTransactionJpaEntity o on o.id = t.reversalOf
            where t.effectiveAt >= :from and t.effectiveAt < :to
            group by e.accountId, e.direction, t.eventType, o.eventType""")
    List<Object[]> sumByAccountDirectionAndEventBetween(@Param("from") Instant from, @Param("to") Instant to);

    /** effectiveAt 이 to 이전인 거래의 분개: [account_id, direction, event_type, 역분개한 원 거래 event_type, sum(amount)] */
    @Query("""
            select e.accountId, e.direction, t.eventType, o.eventType, sum(e.amount)
            from LedgerEntryJpaEntity e join LedgerTransactionJpaEntity t on t.id = e.transactionId
                 left join LedgerTransactionJpaEntity o on o.id = t.reversalOf
            where t.effectiveAt < :to
            group by e.accountId, e.direction, t.eventType, o.eventType""")
    List<Object[]> sumByAccountDirectionAndEventBefore(@Param("to") Instant to);
}
