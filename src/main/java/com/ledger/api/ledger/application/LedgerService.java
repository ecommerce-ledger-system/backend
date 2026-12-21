package com.ledger.api.ledger.application;

import com.ledger.api.ledger.application.port.out.LedgerApiPort;
import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.RecordedLedgerEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Ledger 도메인 서비스: 원장 서비스(ledger-api)에 업무 이벤트 기록을 맡긴다.
 *
 * <p>원장은 별도 서비스라 backend 트랜잭션에 들어오지 않는다. 그래서 유스케이스의 트랜잭션이 커밋되기 <b>전에</b>
 * 원장에 기록하고(거절되면 예외로 유스케이스 트랜잭션도 롤백), 그 트랜잭션이 결국 롤백되면 이번에 새로 기록된 거래를
 * 보상 역분개한다({@link LedgerCompensator}). 원장 기록은 (eventType, eventId) 로 멱등이다.
 *
 * <p>다른 도메인 서비스처럼 {@link Propagation#MANDATORY} 로 유스케이스의 트랜잭션 안에서만 부른다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class LedgerService {

    private final LedgerApiPort ledgerApi;
    private final LedgerCompensator compensator;

    public LedgerService(LedgerApiPort ledgerApi, LedgerCompensator compensator) {
        this.ledgerApi = ledgerApi;
        this.compensator = compensator;
    }

    /**
     * 이벤트들을 원장의 한 트랜잭션으로 기록한다. 지금 트랜잭션이 롤백되면 새로 기록된 거래를 보상 역분개한다.
     *
     * @throws com.ledger.api.ledger.domain.LedgerApiException 원장이 거절함(예치금 부족, 마감된 기간 ...) 또는 연결 실패.
     *                                                          원장에는 아무것도 남지 않는다
     */
    public List<RecordedLedgerEvent> record(List<LedgerEvent> events) {
        if (events.isEmpty()) {
            return List.of();
        }
        List<RecordedLedgerEvent> recorded = ledgerApi.record(events);
        compensator.compensateOnRollback(recorded);
        return recorded;
    }

    /**
     * 회원 예치금 계정을 만든다 (가입). 원장이 응답하지 않으면 예외로 가입도 롤백된다.
     * 원장에 계정만 생기고 가입이 롤백돼도 빈 계정이라 되돌리지 않는다 (회원 id 는 다시 쓰이지 않는다).
     */
    public void registerMemberAccount(long memberId) {
        ledgerApi.registerMemberAccount(memberId);
    }
}
