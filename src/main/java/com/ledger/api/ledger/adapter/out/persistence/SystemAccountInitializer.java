package com.ledger.api.ledger.adapter.out.persistence;

import com.ledger.api.ledger.domain.LedgerAccount;
import com.ledger.api.ledger.domain.SystemAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * 기동할 때 시스템 계정과목({@link SystemAccount})과 그 잔액 행을 없는 것만 만든다. 여러 번 돌아도 결과가 같다.
 * (스키마는 JPA ddl-auto 가 만들고, 기준 데이터는 여기서 채운다.)
 */
@Component
class SystemAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SystemAccountInitializer.class);

    private final LedgerAccountJpaRepository accounts;
    private final LedgerBalanceJpaRepository balances;
    private final Clock clock;

    SystemAccountInitializer(LedgerAccountJpaRepository accounts,
                             LedgerBalanceJpaRepository balances, Clock clock) {
        this.accounts = accounts;
        this.balances = balances;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Instant now = Instant.now(clock);
        int created = 0;
        for (SystemAccount system : SystemAccount.values()) {
            if (accounts.findByCode(system.code()).isEmpty()) {
                accounts.save(LedgerMapper.toNewEntity(LedgerAccount.system(system, now)));
                created++;
            }
        }
        accounts.flush();
        for (LedgerAccountJpaEntity account : accounts.findAll()) {
            if (!balances.existsById(account.getId())) {
                balances.save(new LedgerBalanceJpaEntity(account.getId(), now));
            }
        }
        if (created > 0) {
            log.info("system ledger accounts created: {}", created);
        }
    }
}
