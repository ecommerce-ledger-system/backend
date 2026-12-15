package com.ledger.api.usecase.demo.impl;

import com.ledger.api.common.exception.ConflictException;
import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.time.OverridableClock;
import com.ledger.api.ledger.application.LedgerPeriodService;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.order.application.OrderService;
import com.ledger.api.usecase.demo.DemoDataUseCase;
import com.ledger.api.usecase.demo.dto.DemoDataAppResponse;
import com.ledger.api.usecase.demo.scenario.DemoDataScenario;
import com.ledger.api.usecase.ledger.PostLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.ReadLedgerUseCase;
import com.ledger.api.usecase.ledger.ReverseLedgerTransactionUseCase;
import com.ledger.api.usecase.member.JoinMemberUseCase;
import com.ledger.api.usecase.member.ReadMemberUseCase;
import com.ledger.api.usecase.order.ChangeOrderStatusUseCase;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import com.ledger.api.usecase.order.ReadOrderUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 데모 데이터 유스케이스 구현.
 *
 * <p>생성은 한 트랜잭션으로 묶지 않는다({@link Propagation#NOT_SUPPORTED}): 사건마다 해당 유스케이스가 트랜잭션을 열어,
 * 실제 API 호출과 같은 단위로 커밋된다. 삭제는 세 도메인을 한 트랜잭션에서 지운다.
 * 생성과 삭제는 이 인스턴스 안에서 한 번에 하나만 돈다.
 */
@Service
public class DemoDataUseCaseImpl implements DemoDataUseCase {

    private final AtomicBoolean running = new AtomicBoolean();

    private final OverridableClock clock;
    private final DemoDataScenario scenario;
    private final ReadMemberUseCase readMember;
    private final ReadOrderUseCase readOrder;
    private final ReadLedgerUseCase readLedger;
    private final MemberService memberService;
    private final OrderService orderService;
    private final LedgerPeriodService ledgerPeriodService;
    private final long randomSeed;

    public DemoDataUseCaseImpl(OverridableClock clock,
                               JoinMemberUseCase joinMember,
                               PostLedgerTransactionUseCase postTransaction,
                               ReverseLedgerTransactionUseCase reverseTransaction,
                               CreateOrderUseCase createOrder,
                               ChangeOrderStatusUseCase changeOrderStatus,
                               ReadMemberUseCase readMember,
                               ReadOrderUseCase readOrder,
                               ReadLedgerUseCase readLedger,
                               MemberService memberService,
                               OrderService orderService,
                               LedgerPeriodService ledgerPeriodService,
                               @Value("${app.demo-data.random-seed:20261101}") long randomSeed) {
        this.clock = clock;
        this.scenario = new DemoDataScenario(clock, joinMember, postTransaction, reverseTransaction,
                createOrder, changeOrderStatus);
        this.readMember = readMember;
        this.readOrder = readOrder;
        this.readLedger = readLedger;
        this.memberService = memberService;
        this.orderService = orderService;
        this.ledgerPeriodService = ledgerPeriodService;
        this.randomSeed = randomSeed;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public DemoDataAppResponse generate() {
        acquire();
        try {
            requireEmpty();
            DemoDataScenario.Result result = scenario.run(clock.instant(), randomSeed);
            long transactions = readLedger.readTransactions(null, null, PageQuery.of(0, 1)).totalElements();
            return new DemoDataAppResponse(result.from(), result.to(), result.members(), result.orders(),
                    transactions, result.failures());
        } finally {
            running.set(false);
        }
    }

    @Override
    @Transactional
    public void deleteAll() {
        acquire();
        try {
            orderService.deleteAll();
            memberService.deleteAll();
            ledgerPeriodService.deleteAll();
        } finally {
            running.set(false);
        }
    }

    private void acquire() {
        if (!running.compareAndSet(false, true)) {
            throw new ConflictException("데모 데이터 생성 또는 삭제가 진행 중입니다. 끝난 뒤 다시 요청하세요.");
        }
    }

    /** 다른 데이터와 섞이지 않게, 회원·주문·원장 거래·마감 기간이 하나도 없을 때만 만든다. */
    private void requireEmpty() {
        PageQuery one = PageQuery.of(0, 1);
        boolean empty = readMember.readAll(one).totalElements() == 0
                && readOrder.readAll(one).totalElements() == 0
                && readLedger.readTransactions(null, null, one).totalElements() == 0
                && readLedger.readClosedPeriods().isEmpty();
        if (!empty) {
            throw new ConflictException("이미 데이터가 있어 데모 데이터를 만들 수 없습니다. "
                    + "DELETE /api/v1/admin/demo-data 로 먼저 초기화하세요.");
        }
    }
}
