package com.ledger.api.ledger.application.port.out;

import com.ledger.api.ledger.domain.LedgerEvent;
import com.ledger.api.ledger.domain.RecordedLedgerEvent;

import java.time.Instant;
import java.util.List;

/**
 * 원장 서비스(ledger-api). 원장은 별도 서비스라 backend 트랜잭션에 들어오지 않는다.
 *
 * <p>모든 쓰기는 ledger-api 쪽에서 멱등이다 (같은 이벤트·같은 거래의 역분개는 한 번만 기록된다).
 * 거절되면 {@link com.ledger.api.ledger.domain.LedgerApiException} 을 던진다.
 */
public interface LedgerApiPort {

    /** 이벤트들을 원장의 한 트랜잭션으로 기록한다. 하나라도 거절되면 아무것도 기록되지 않는다. */
    List<RecordedLedgerEvent> record(List<LedgerEvent> events);

    /** backend 트랜잭션이 롤백됐을 때 원장 거래를 역분개로 되돌린다 (주문 거래 포함). */
    void compensate(long transactionId, String memo);

    /** 회원 예치금 계정을 만든다. 이미 있으면 아무것도 하지 않는다. */
    void registerMemberAccount(long memberId);

    /** 예치금 충전 (원장 공개 API 와 같은 규칙). 거래 id 를 돌려준다. 데모 데이터에서 쓴다. */
    long chargeDeposit(long memberId, String eventId, String referenceId, Instant effectiveAt, long amount, String memo);

    /** 예치금 충전·결산 정리 분개 역분개 (원장 공개 API 와 같은 규칙). 데모 데이터에서 쓴다. */
    void reverse(long transactionId, Instant effectiveAt, String memo);

    /** 원장 거래 수 */
    long countTransactions();

    /** 마감한 회계 기간 수 */
    int countClosedPeriods();

    /** 원장을 처음 상태로 되돌린다 (데모 데이터 초기화). */
    void reset();
}
