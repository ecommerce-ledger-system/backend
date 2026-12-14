package com.ledger.api.usecase.ledger.dto;

import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerEntry;
import com.ledger.api.ledger.domain.LedgerTransaction;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 원장 거래와 분개 */
public record LedgerTransactionAppResponse(
        long transactionId,
        String eventType,
        String eventId,
        String referenceId,
        Instant effectiveAt,
        Instant recordedAt,
        String memo,
        Long reversalOf,
        List<LedgerEntryAppResponse> entries
) {
    /**
     * 거래들을 응답으로 바꾼다. 분개의 계정 코드·이름은 {@code accountsById} 로 한 번에 찾는다.
     */
    public static List<LedgerTransactionAppResponse> listOf(List<LedgerTransaction> transactions,
                                                            Function<Collection<Long>, Map<Long, LedgerAccount>> accountsById) {
        List<Long> ids = transactions.stream()
                .flatMap(t -> t.getEntries().stream().map(LedgerEntry::getAccountId))
                .distinct().toList();
        Map<Long, LedgerAccount> accounts = ids.isEmpty() ? Map.of() : accountsById.apply(ids);
        return transactions.stream().map(t -> new LedgerTransactionAppResponse(
                t.getId(), t.getEventType().name(), t.getEventId(), t.getReferenceId(), t.getEffectiveAt(),
                t.getRecordedAt(), t.getMemo(), t.getReversalOf(),
                t.getEntries().stream()
                        .map(e -> LedgerEntryAppResponse.from(e, accounts.get(e.getAccountId())))
                        .toList()
        )).toList();
    }
}
