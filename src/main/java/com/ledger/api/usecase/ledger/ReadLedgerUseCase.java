package com.ledger.api.usecase.ledger;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.usecase.ledger.dto.AccountEntryAppResponse;
import com.ledger.api.usecase.ledger.dto.LedgerAccountAppResponse;
import com.ledger.api.usecase.ledger.dto.LedgerTransactionAppResponse;

import java.util.List;

/** 원장 조회 유스케이스. */
public interface ReadLedgerUseCase {

    /** 거래 목록 (분개 포함), 최신 순. referenceId, eventType 은 null 이면 거르지 않는다. */
    PageResult<LedgerTransactionAppResponse> readTransactions(String referenceId, String eventType, PageQuery pageQuery);

    /** 시산표. adjusted=false 면 결산 정리 분개를 뺀 수정 전 시산표. */
    List<LedgerAccountAppResponse> readTrialBalance(boolean adjusted);

    LedgerAccountAppResponse readMemberAccount(long memberId);

    LedgerAccountAppResponse readAccount(long accountId);

    /** 계정별 원장, 최신 순 */
    PageResult<AccountEntryAppResponse> readAccountEntries(long accountId, PageQuery pageQuery);
}
