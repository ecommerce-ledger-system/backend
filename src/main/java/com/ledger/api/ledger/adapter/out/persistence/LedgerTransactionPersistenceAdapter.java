package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.ledger.application.port.out.LedgerTransactionRepositoryPort;
import com.ledger.api.ledger.domain.AccountEntryLine;
import com.ledger.api.ledger.domain.AccountMovement;
import com.ledger.api.ledger.domain.Direction;
import com.ledger.api.ledger.domain.LedgerConcurrentModificationException;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.LedgerTransaction;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** 아웃바운드 어댑터 — {@link LedgerTransactionRepositoryPort} 의 JPA 구현. */
@Component
public class LedgerTransactionPersistenceAdapter implements LedgerTransactionRepositoryPort {

    private final LedgerTransactionJpaRepository transactions;
    private final LedgerEntryJpaRepository entries;

    LedgerTransactionPersistenceAdapter(LedgerTransactionJpaRepository transactions,
                                        LedgerEntryJpaRepository entries) {
        this.transactions = transactions;
        this.entries = entries;
    }

    @Override
    public Optional<LedgerTransaction> findByEvent(LedgerEventType eventType, String eventId) {
        return transactions.findByEventTypeAndEventId(eventType, eventId)
                .map(t -> LedgerMapper.toDomain(t, entries.findByTransactionIdInOrderByIdAsc(List.of(t.getId()))));
    }

    @Override
    public Optional<LedgerTransaction> findById(long transactionId) {
        return transactions.findById(transactionId)
                .map(t -> LedgerMapper.toDomain(t, entries.findByTransactionIdInOrderByIdAsc(List.of(t.getId()))));
    }

    @Override
    public LedgerTransaction save(LedgerTransaction transaction) {
        LedgerTransactionJpaEntity saved;
        try {
            saved = transactions.saveAndFlush(new LedgerTransactionJpaEntity(transaction.getEventType(),
                    transaction.getEventId(), transaction.getReferenceId(), transaction.getEffectiveAt(),
                    transaction.getRecordedAt(), transaction.getMemo(), transaction.getReversalOf()));
        } catch (DataIntegrityViolationException e) {
            throw new LedgerConcurrentModificationException(
                    transaction.getEventType() + " " + transaction.getEventId(), e);
        }
        List<LedgerEntryJpaEntity> savedEntries = entries.saveAllAndFlush(transaction.getEntries().stream()
                .map(e -> new LedgerEntryJpaEntity(saved.getId(), e.getAccountId(), e.getDirection(), e.getAmount(),
                        e.getCreatedAt()))
                .toList());
        return LedgerMapper.toDomain(saved, savedEntries);
    }

    @Override
    public PageResult<LedgerTransaction> findAll(String referenceId, LedgerEventType eventType, PageQuery pageQuery) {
        Page<LedgerTransactionJpaEntity> page = transactions.search(referenceId, eventType,
                PageRequest.of(pageQuery.page(), pageQuery.size()));
        List<Long> ids = page.getContent().stream().map(LedgerTransactionJpaEntity::getId).toList();
        Map<Long, List<LedgerEntryJpaEntity>> entriesById = ids.isEmpty() ? Map.of()
                : entries.findByTransactionIdInOrderByIdAsc(ids).stream()
                .collect(Collectors.groupingBy(LedgerEntryJpaEntity::getTransactionId));
        return PageResult.of(
                page.getContent().stream()
                        .map(t -> LedgerMapper.toDomain(t, entriesById.getOrDefault(t.getId(), List.of())))
                        .toList(),
                pageQuery.page(), pageQuery.size(), page.getTotalElements());
    }

    @Override
    public PageResult<AccountEntryLine> findEntriesOfAccount(long accountId, PageQuery pageQuery) {
        Page<AccountEntryLine> page = entries.findLinesOfAccount(accountId,
                PageRequest.of(pageQuery.page(), pageQuery.size()));
        return PageResult.of(page.getContent(), pageQuery.page(), pageQuery.size(), page.getTotalElements());
    }

    @Override
    public List<LedgerTransaction.BalanceDelta> sumByAccount(LedgerEventType eventType) {
        Map<Long, long[]> sums = new TreeMap<>();
        for (Object[] row : entries.sumByAccountAndDirection(eventType)) {
            long[] sum = sums.computeIfAbsent((Long) row[0], id -> new long[2]);
            sum[row[1] == Direction.DEBIT ? 0 : 1] += ((Number) row[2]).longValue();
        }
        return sums.entrySet().stream()
                .map(e -> new LedgerTransaction.BalanceDelta(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();
    }

    @Override
    public List<AccountMovement> sumByAccount(Instant from, Instant to) {
        List<Object[]> rows = from == null
                ? entries.sumByAccountDirectionAndEventBefore(to)
                : entries.sumByAccountDirectionAndEventBetween(from, to);
        Map<Long, AccountMovement> sums = new TreeMap<>();
        for (Object[] row : rows) {
            long accountId = (Long) row[0];
            AccountMovement part = AccountMovement.of(accountId, (Direction) row[1], ((Number) row[4]).longValue(),
                    (LedgerEventType) row[2], (LedgerEventType) row[3]);
            sums.merge(accountId, part, AccountMovement::plus);
        }
        return List.copyOf(sums.values());
    }

    @Override
    public Optional<Instant> findEarliestEffectiveAt(Instant from, Instant to) {
        return (from == null
                ? transactions.findFirstByEffectiveAtLessThanOrderByEffectiveAtAsc(to)
                : transactions.findFirstByEffectiveAtGreaterThanEqualAndEffectiveAtLessThanOrderByEffectiveAtAsc(from, to))
                .map(LedgerTransactionJpaEntity::getEffectiveAt);
    }

    @Override
    public void deleteAll() {
        entries.deleteAllInBatch();
        transactions.deleteAllInBatch();
    }
}
