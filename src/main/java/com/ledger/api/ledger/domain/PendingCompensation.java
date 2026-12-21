package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * 아직 끝나지 않은 보상 역분개. backend 트랜잭션이 롤백됐는데 원장 거래를 되돌리지 못했을 때 남겨 두고 다시 시도한다.
 *
 * @param id            null 이면 아직 저장 전
 * @param transactionId 되돌릴 원장 거래 id
 * @param attempts      시도한 횟수 (처음 실패 포함)
 * @param doneAt        보상이 끝난 시각. null 이면 아직
 */
public record PendingCompensation(
        Long id,
        long transactionId,
        String memo,
        int attempts,
        String lastError,
        Instant createdAt,
        Instant updatedAt,
        Instant doneAt
) {
    private static final int MAX_ERROR_LENGTH = 500;

    public PendingCompensation {
        Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
        Objects.requireNonNull(updatedAt, "updatedAt은 필수입니다.");
        lastError = truncate(lastError);
    }

    public static PendingCompensation firstFailure(long transactionId, String memo, String error, Instant now) {
        return new PendingCompensation(null, transactionId, memo, 1, error, now, now, null);
    }

    public PendingCompensation succeeded(Instant now) {
        return new PendingCompensation(id, transactionId, memo, attempts + 1, lastError, createdAt, now, now);
    }

    public PendingCompensation failedAgain(String error, Instant now) {
        return new PendingCompensation(id, transactionId, memo, attempts + 1, error, createdAt, now, null);
    }

    public boolean isDone() {
        return doneAt != null;
    }

    private static String truncate(String error) {
        if (error == null || error.length() <= MAX_ERROR_LENGTH) {
            return error;
        }
        return error.substring(0, MAX_ERROR_LENGTH);
    }
}
