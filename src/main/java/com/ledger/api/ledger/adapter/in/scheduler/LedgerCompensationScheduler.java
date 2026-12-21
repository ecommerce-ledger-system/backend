package com.ledger.api.ledger.adapter.in.scheduler;

import com.ledger.api.ledger.application.LedgerCompensator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 끝나지 않은 보상 역분개를 주기적으로 다시 시도한다. app.ledger-api.compensation-retry.enabled=false 면 끈다. */
@Component
@ConditionalOnProperty(name = "app.ledger-api.compensation-retry.enabled", havingValue = "true", matchIfMissing = true)
class LedgerCompensationScheduler {

    private final LedgerCompensator compensator;

    LedgerCompensationScheduler(LedgerCompensator compensator) {
        this.compensator = compensator;
    }

    @Scheduled(fixedDelayString = "${app.ledger-api.compensation-retry.delay:PT30S}",
            initialDelayString = "${app.ledger-api.compensation-retry.delay:PT30S}")
    void retry() {
        compensator.retryPending();
    }
}
