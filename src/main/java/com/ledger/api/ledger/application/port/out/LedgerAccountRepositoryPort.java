package com.ledger.api.ledger.application.port.out;

import java.time.Instant;
import com.ledger.api.ledger.domain.AccountBalance;
import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerBalance;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 아웃바운드 포트 — 계정과 잔액 저장소.
 */
public interface LedgerAccountRepositoryPort {

    Optional<LedgerAccount> findByCode(String code);

    Optional<LedgerAccount> findMemberAccount(long memberId);

    List<LedgerAccount> findAllById(Collection<Long> accountIds);

    Optional<AccountBalance> findAccountBalance(long accountId);

    /** 모든 계정과 잔액 (순서 없음) */
    List<AccountBalance> findAllAccountBalances();

    /**
     * 새 계정과 0원 잔액을 함께 저장한다.
     *
     * @throws com.ledger.api.ledger.domain.LedgerConcurrentModificationException 같은 계정이 동시에 만들어진 경우
     */
    LedgerAccount create(LedgerAccount account);

    /**
     * 잔액을 쓰기 잠금으로 읽는다. 트랜잭션이 끝날 때까지 다른 전기는 기다린다.
     * 교착을 피하려면 부르는 쪽이 account id 오름차순으로 부른다.
     */
    Optional<LedgerBalance> lockBalance(long accountId);

    /** 잠근 잔액의 바뀐 값을 저장한다. */
    void saveBalance(LedgerBalance balance);

    /** 회원 예치금 계정과 그 잔액을 지우고, 남은 시스템 계정 잔액을 0 으로 되돌린다. 데모 데이터 초기화에만 쓴다. */
    void deleteMemberAccountsAndResetBalances(Instant now);
}
