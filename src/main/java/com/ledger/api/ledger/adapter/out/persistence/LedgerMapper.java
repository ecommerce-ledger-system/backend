package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerBalance;
import com.ledger.api.ledger.domain.LedgerEntry;
import com.ledger.api.ledger.domain.LedgerTransaction;

import java.util.List;

/** 도메인 모델 ↔ 영속성 엔티티 변환. 어댑터 내부 전용. */
final class LedgerMapper {

    private LedgerMapper() {
    }

    static LedgerAccount toDomain(LedgerAccountJpaEntity e) {
        return LedgerAccount.reconstitute(e.getId(), e.getCode(), e.getName(), e.getType(), e.getNormalBalance(),
                e.getCurrency(), e.getOwnerType(), e.getOwnerId(), e.getCreatedAt());
    }

    static LedgerAccountJpaEntity toNewEntity(LedgerAccount a) {
        return new LedgerAccountJpaEntity(a.getCode(), a.getName(), a.getType(), a.getNormalBalance(), a.getCurrency(),
                a.getOwnerType(), a.getOwnerId(), a.getCreatedAt());
    }

    static LedgerBalance toDomain(LedgerBalanceJpaEntity e) {
        return LedgerBalance.reconstitute(e.getAccountId(), e.getDebitTotal(), e.getCreditTotal(), e.getBalance(),
                e.getVersion(), e.getUpdatedAt());
    }

    static LedgerEntry toDomain(LedgerEntryJpaEntity e) {
        return LedgerEntry.reconstitute(e.getId(), e.getTransactionId(), e.getAccountId(), e.getDirection(),
                e.getAmount(), e.getCreatedAt());
    }

    static LedgerTransaction toDomain(LedgerTransactionJpaEntity t, List<LedgerEntryJpaEntity> entries) {
        return LedgerTransaction.reconstitute(t.getId(), t.getEventType(), t.getEventId(), t.getReferenceId(),
                t.getEffectiveAt(), t.getRecordedAt(), t.getMemo(), t.getReversalOf(),
                entries.stream().map(LedgerMapper::toDomain).toList());
    }
}
