package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.application.port.out.LedgerCompensationRepositoryPort;
import com.ledger.api.ledger.domain.PendingCompensation;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
class LedgerCompensationPersistenceAdapter implements LedgerCompensationRepositoryPort {

    private final LedgerCompensationJpaRepository repository;

    LedgerCompensationPersistenceAdapter(LedgerCompensationJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public PendingCompensation save(PendingCompensation c) {
        return toDomain(repository.save(new LedgerCompensationJpaEntity(c.id(), c.transactionId(), c.memo(),
                c.attempts(), c.lastError(), c.createdAt(), c.updatedAt(), c.doneAt())));
    }

    @Override
    public List<PendingCompensation> findRetryable(int maxAttempts, int limit) {
        return repository.findRetryable(maxAttempts, PageRequest.of(0, limit)).stream()
                .map(LedgerCompensationPersistenceAdapter::toDomain).toList();
    }

    private static PendingCompensation toDomain(LedgerCompensationJpaEntity e) {
        return new PendingCompensation(e.getId(), e.getTransactionId(), e.getMemo(), e.getAttempts(), e.getLastError(),
                e.getCreatedAt(), e.getUpdatedAt(), e.getDoneAt());
    }
}
