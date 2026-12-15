package com.ledger.api.ledger.application.port.out;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.ledger.domain.AccountEntryLine;
import com.ledger.api.ledger.domain.AccountMovement;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.LedgerTransaction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 아웃바운드 포트 — 원장 거래와 분개 저장소. INSERT 만 한다.
 */
public interface LedgerTransactionRepositoryPort {

    Optional<LedgerTransaction> findByEvent(LedgerEventType eventType, String eventId);

    /** 거래 (분개 포함) */
    Optional<LedgerTransaction> findById(long transactionId);

    /**
     * 새 거래와 분개를 저장하고 식별자가 채워진 거래를 돌려준다.
     *
     * @throws com.ledger.api.ledger.domain.LedgerConcurrentModificationException 같은 이벤트가 동시에 기록된 경우
     */
    LedgerTransaction save(LedgerTransaction transaction);

    /** 거래 목록 (분개 포함), 최신 순. 조건이 null 이면 거르지 않는다. */
    PageResult<LedgerTransaction> findAll(String referenceId, LedgerEventType eventType, PageQuery pageQuery);

    /** 한 계정의 분개, 최신 순 */
    PageResult<AccountEntryLine> findEntriesOfAccount(long accountId, PageQuery pageQuery);

    /** 이 이벤트로 기록된 분개와 그 역분개의 계정별 차변·대변 합 */
    List<LedgerTransaction.BalanceDelta> sumByAccount(LedgerEventType eventType);

    /**
     * effectiveAt 이 [from, to) 인 거래의 분개를 계정별로 합친다. 결산 정리 분개·마감 분개 몫(그 역분개 포함)도 따로 센다.
     *
     * @param from 포함. null 이면 처음부터
     * @param to   미포함
     */
    List<AccountMovement> sumByAccount(Instant from, Instant to);

    /**
     * effectiveAt 이 [from, to) 인 거래 중 가장 이른 effectiveAt.
     *
     * @param from 포함. null 이면 처음부터
     */
    Optional<Instant> findEarliestEffectiveAt(Instant from, Instant to);

    /** 모든 거래와 분개를 지운다. 데모 데이터 초기화에만 쓴다. */
    void deleteAll();
}
