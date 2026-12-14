package com.ledger.api.usecase.ledger;

import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;

/** 회계 기간(월) 마감 취소 유스케이스. */
public interface ReopenAccountingPeriodUseCase {

    /**
     * 가장 최근에 마감한 기간의 마감을 취소하고, 다시 열린 그 기간의 시산표를 돌려준다.
     *
     * @param period "2026-11" (한국 시간 기준 달)
     */
    PeriodTrialBalanceAppResponse reopen(String period);
}
