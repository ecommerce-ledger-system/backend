package com.ledger.api.usecase.ledger.impl;

import com.ledger.api.ledger.application.LedgerPeriodService;
import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.usecase.ledger.CloseAccountingPeriodUseCase;
import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 기간 마감 유스케이스 구현. 트랜잭션 경계가 여기에 있다 — 기간·기간 잔액 INSERT 가 함께 커밋되고,
 * 커밋할 때까지 시스템 계정 잔액 잠금을 쥐고 있어 그동안 들어오는 원장 기록은 기다린다.
 */
@Service
public class CloseAccountingPeriodUseCaseImpl implements CloseAccountingPeriodUseCase {

    private final LedgerPeriodService periodService;

    public CloseAccountingPeriodUseCaseImpl(LedgerPeriodService periodService) {
        this.periodService = periodService;
    }

    @Override
    @Transactional
    public PeriodTrialBalanceAppResponse close(String period) {
        return PeriodTrialBalanceAppResponse.from(periodService.close(AccountingPeriod.parseMonth(period)));
    }
}
