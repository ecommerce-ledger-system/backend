package com.ledger.api.usecase.ledger;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.page.PageQuery;
import com.ledger.api.usecase.member.JoinMemberUseCase;
import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** 같은 회원 예치금으로 동시에 주문해도 잔액보다 많이 빠지지 않는다. */
@SpringBootTest
class LedgerConcurrencyTest {

    @Autowired
    private JoinMemberUseCase joinMemberUseCase;
    @Autowired
    private CreateOrderUseCase createOrderUseCase;
    @Autowired
    private PostLedgerTransactionUseCase postLedgerTransactionUseCase;
    @Autowired
    private ReadLedgerUseCase readLedgerUseCase;

    @Test
    @DisplayName("예치금 5,000원으로 1,000원짜리 예치금 주문 10건을 동시에 넣으면 최대 5건만 성공하고 잔액은 음수가 되지 않는다")
    void concurrentDepositOrders() throws Exception {
        long buyer = joinMemberUseCase.join(new JoinMemberAppRequest("cc-b-" + UUID.randomUUID() + "@example.com")).id();
        long seller = joinMemberUseCase.join(new JoinMemberAppRequest("cc-s-" + UUID.randomUUID() + "@example.com")).id();
        postLedgerTransactionUseCase.post(new PostLedgerTransactionAppRequest("DEPOSIT_CHARGED", "cc:" + buyer,
                "member:" + buyer, Instant.now(), 5_000, buyer, null, null));

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    createOrderUseCase.create(new CreateOrderAppRequest(buyer, seller, "CARD", 0, 1_000));
                    return true;
                } catch (BusinessException e) {
                    return false; // 잔액 부족(409) 또는 잠금 대기 초과(409)
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        long succeeded = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                succeeded++;
            }
        }
        pool.shutdown();

        long balance = readLedgerUseCase.readMemberAccount(buyer).balance();
        long reserved = readLedgerUseCase.readTransactions(null, "DEPOSIT_RESERVED", new PageQuery(0, 100)).content()
                .stream().filter(t -> t.entries().stream().anyMatch(e -> e.accountCode().equals(String.valueOf(10_000 + buyer))))
                .count();
        assertThat(succeeded).isBetween(1L, 5L);
        assertThat(reserved).isEqualTo(succeeded);
        assertThat(balance).isEqualTo(5_000 - 1_000 * succeeded).isNotNegative();
    }
}
