package com.ledger.api.ledger.application;

import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.PostingInput;

import java.time.Instant;
import java.util.Objects;

/**
 * 원장 기록 요청.
 *
 * @param eventId     같은 (eventType, eventId) 는 한 번만 기록된다
 * @param referenceId 업무 대상 (예: order:1, member:3)
 * @param effectiveAt 업무상 발생 시각
 */
public record LedgerPostCommand(
        LedgerEventType eventType,
        String eventId,
        String referenceId,
        Instant effectiveAt,
        PostingInput input,
        String memo
) {
    public LedgerPostCommand {
        Objects.requireNonNull(eventType, "eventType은 필수입니다.");
        Objects.requireNonNull(effectiveAt, "effectiveAt은 필수입니다.");
        Objects.requireNonNull(input, "input은 필수입니다.");
    }
}
