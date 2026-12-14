package com.ledger.api.usecase.ledger.impl;

import com.ledger.api.ledger.application.LedgerPeriodService;
import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.usecase.ledger.ReopenAccountingPeriodUseCase;
import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 기간 마감 취소 유스케이스 구현. 트랜잭션 경계가 여기에 있다 — 기간·기간 잔액 삭제와 마감 분개의 역분개가 함께 커밋된다.
 */
@Service
public class ReopenAccountingPeriodUseCaseImpl implements ReopenAccountingPeriodUseCase {

    private final LedgerPeriodService periodService;

    public ReopenAccountingPeriodUseCaseImpl(LedgerPeriodService periodService) {
        this.periodService = periodService;
    }

    @Override
    @Transactional
    public PeriodTrialBalanceAppResponse reopen(String period) {
        return PeriodTrialBalanceAppResponse.from(periodService.reopen(AccountingPeriod.parseMonth(period)));
    }
}
