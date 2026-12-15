package com.ledger.api.ledger.adapter.out.persistence;

import java.time.Instant;
import com.ledger.api.ledger.application.port.out.LedgerAccountRepositoryPort;
import com.ledger.api.ledger.domain.AccountBalance;
import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.LedgerBalance;
import com.ledger.api.ledger.domain.LedgerConcurrentModificationException;
import com.ledger.api.ledger.domain.SystemAccountMissingException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 아웃바운드 어댑터 — {@link LedgerAccountRepositoryPort} 의 JPA 구현. */
@Component
public class LedgerAccountPersistenceAdapter implements LedgerAccountRepositoryPort {

    private final LedgerAccountJpaRepository accounts;
    private final LedgerBalanceJpaRepository balances;

    LedgerAccountPersistenceAdapter(LedgerAccountJpaRepository accounts,
                                    LedgerBalanceJpaRepository balances) {
        this.accounts = accounts;
        this.balances = balances;
    }

    @Override
    public Optional<LedgerAccount> findByCode(String code) {
        return accounts.findByCode(code).map(LedgerMapper::toDomain);
    }

    @Override
    public Optional<LedgerAccount> findMemberAccount(long memberId) {
        return accounts.findByOwnerTypeAndOwnerId(LedgerAccount.OWNER_MEMBER, memberId).map(LedgerMapper::toDomain);
    }

    @Override
    public List<LedgerAccount> findAllById(Collection<Long> accountIds) {
        return accounts.findAllById(accountIds).stream().map(LedgerMapper::toDomain).toList();
    }

    @Override
    public Optional<AccountBalance> findAccountBalance(long accountId) {
        return accounts.findById(accountId).map(account -> new AccountBalance(LedgerMapper.toDomain(account),
                balances.findById(accountId).map(LedgerMapper::toDomain)
                        .orElseThrow(() -> new SystemAccountMissingException("잔액 account_id=" + accountId))));
    }

    @Override
    public List<AccountBalance> findAllAccountBalances() {
        Map<Long, LedgerBalanceJpaEntity> byId = balances.findAll().stream()
                .collect(Collectors.toMap(LedgerBalanceJpaEntity::getAccountId, Function.identity()));
        return accounts.findAll().stream()
                .map(account -> {
                    LedgerBalanceJpaEntity balance = byId.get(account.getId());
                    if (balance == null) {
                        throw new SystemAccountMissingException("잔액 account_id=" + account.getId());
                    }
                    return new AccountBalance(LedgerMapper.toDomain(account), LedgerMapper.toDomain(balance));
                })
                .toList();
    }

    @Override
    public LedgerAccount create(LedgerAccount account) {
        try {
            LedgerAccountJpaEntity saved = accounts.saveAndFlush(LedgerMapper.toNewEntity(account));
            balances.saveAndFlush(new LedgerBalanceJpaEntity(saved.getId(), account.getCreatedAt()));
            return LedgerMapper.toDomain(saved);
        } catch (DataIntegrityViolationException e) {
            throw new LedgerConcurrentModificationException("계정 " + account.getCode(), e);
        }
    }

    @Override
    public Optional<LedgerBalance> lockBalance(long accountId) {
        try {
            return balances.findForUpdate(accountId).map(LedgerMapper::toDomain);
        } catch (PessimisticLockingFailureException e) {
            throw new LedgerConcurrentModificationException("잔액 account_id=" + accountId, e);
        }
    }

    @Override
    public void saveBalance(LedgerBalance balance) {
        LedgerBalanceJpaEntity entity = balances.findById(balance.getAccountId())
                .orElseThrow(() -> new SystemAccountMissingException("잔액 account_id=" + balance.getAccountId()));
        entity.update(balance.getDebitTotal(), balance.getCreditTotal(), balance.getBalance(), balance.getVersion(),
                balance.getUpdatedAt());
    }

    @Override
    public void deleteMemberAccountsAndResetBalances(Instant now) {
        balances.deleteByOwnerType(LedgerAccount.OWNER_MEMBER);
        accounts.deleteByOwnerType(LedgerAccount.OWNER_MEMBER);
        balances.resetAll(now);
    }
}
