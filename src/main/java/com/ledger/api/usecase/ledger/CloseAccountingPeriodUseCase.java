package com.ledger.api.usecase.ledger;

import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;

/** 회계 기간(월) 마감 유스케이스. */
public interface CloseAccountingPeriodUseCase {

    /**
     * 기간을 마감하고 그 기간 시산표를 돌려준다.
     *
     * @param period "2026-11" (한국 시간 기준 달)
     */
    PeriodTrialBalanceAppResponse close(String period);
}
