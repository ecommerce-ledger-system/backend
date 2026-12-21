package com.ledger.api.ledger.application.port.out;

import com.ledger.api.ledger.domain.PendingCompensation;

import java.util.List;

public interface LedgerCompensationRepositoryPort {

    PendingCompensation save(PendingCompensation compensation);

    /** 끝나지 않았고 시도 횟수가 maxAttempts 미만인 보상, 오래된 순으로 최대 limit 건 */
    List<PendingCompensation> findRetryable(int maxAttempts, int limit);
}
