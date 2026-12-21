package com.ledger.api.ledger.application;

import com.ledger.api.ledger.application.port.out.LedgerApiPort;
import com.ledger.api.ledger.application.port.out.LedgerCompensationRepositoryPort;
import com.ledger.api.ledger.domain.PendingCompensation;
import com.ledger.api.ledger.domain.RecordedLedgerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * 보상 역분개: 원장에 기록한 뒤 backend 트랜잭션이 롤백되면(낙관적 락 충돌, 커밋 실패 ...) 그 거래를 원장에서 되돌린다.
 *
 * <p>트랜잭션이 끝난 뒤(afterCompletion) 원장에 역분개를 요청한다. 원장이 응답하지 않으면 {@code ledger_compensation} 에
 * 남기고 {@link #retryPending()} 이 주기적으로 다시 시도한다. 역분개는 원장에서 멱등이라 여러 번 보내도 한 번만 기록된다.
 *
 * <p>되돌린 이벤트의 id(order:{주문 번호}, order_history:{이력 id})는 다시 쓰이지 않는다. 롤백된 주문·이력의 id 는
 * 데이터베이스가 다시 주지 않으므로, 같은 요청을 다시 하면 새 id 로 새로 기록된다.
 */
@Component
public class LedgerCompensator {

    private static final Logger log = LoggerFactory.getLogger(LedgerCompensator.class);

    static final int MAX_ATTEMPTS = 10;
    private static final int RETRY_BATCH = 50;

    private final LedgerApiPort ledgerApi;
    private final LedgerCompensationRepositoryPort repository;
    private final TransactionTemplate newTransaction;
    private final Clock clock;

    public LedgerCompensator(LedgerApiPort ledgerApi, LedgerCompensationRepositoryPort repository,
                             PlatformTransactionManager transactionManager, Clock clock) {
        this.ledgerApi = ledgerApi;
        this.repository = repository;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /** 지금 트랜잭션이 롤백되면, 이번에 새로 기록된(created) 거래를 나중 것부터 되돌린다. */
    public void compensateOnRollback(List<RecordedLedgerEvent> recorded) {
        List<RecordedLedgerEvent> created = recorded.stream().filter(RecordedLedgerEvent::created).toList().reversed();
        if (created.isEmpty() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    created.forEach(LedgerCompensator.this::compensate);
                } else if (status == STATUS_UNKNOWN) {
                    log.error("ledger compensation skipped: transaction outcome unknown, check manually. transactions={}",
                            created.stream().map(RecordedLedgerEvent::transactionId).toList());
                }
            }
        });
    }

    /** 끝나지 않은 보상을 다시 시도한다. 끝낸 건수를 돌려준다. */
    public int retryPending() {
        int done = 0;
        for (PendingCompensation pending : repository.findRetryable(MAX_ATTEMPTS, RETRY_BATCH)) {
            Instant now = clock.instant();
            try {
                ledgerApi.compensate(pending.transactionId(), pending.memo());
                save(pending.succeeded(now));
                done++;
                log.info("ledger compensation retried: transactionId={}, attempts={}",
                        pending.transactionId(), pending.attempts() + 1);
            } catch (RuntimeException e) {
                PendingCompensation failed = pending.failedAgain(e.getMessage(), now);
                save(failed);
                if (failed.attempts() >= MAX_ATTEMPTS) {
                    log.error("ledger compensation gave up after {} attempts, fix manually: transactionId={}",
                            failed.attempts(), pending.transactionId(), e);
                }
            }
        }
        return done;
    }

    private void compensate(RecordedLedgerEvent event) {
        String memo = "보상: backend 트랜잭션 롤백 (" + event.eventType() + " " + event.eventId() + ")";
        try {
            ledgerApi.compensate(event.transactionId(), memo);
            log.warn("ledger compensated: transactionId={}, eventType={}, eventId={}",
                    event.transactionId(), event.eventType(), event.eventId());
        } catch (RuntimeException e) {
            log.error("ledger compensation failed, will retry: transactionId={}, eventType={}, eventId={}",
                    event.transactionId(), event.eventType(), event.eventId(), e);
            save(PendingCompensation.firstFailure(event.transactionId(), memo, e.getMessage(), clock.instant()));
        }
    }

    /** 롤백이 끝난 뒤라 원래 트랜잭션에 참여하지 않도록 새 트랜잭션에서 저장한다. */
    private void save(PendingCompensation compensation) {
        newTransaction.executeWithoutResult(status -> repository.save(compensation));
    }
}
