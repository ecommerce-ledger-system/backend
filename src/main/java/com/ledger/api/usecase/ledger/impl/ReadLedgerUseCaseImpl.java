package com.ledger.api.usecase.ledger.impl;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.ledger.application.LedgerPeriodService;
import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.ledger.domain.AccountingPeriod;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.LedgerTransaction;
import com.ledger.api.usecase.ledger.ReadLedgerUseCase;
import com.ledger.api.usecase.ledger.dto.AccountEntryAppResponse;
import com.ledger.api.usecase.ledger.dto.AccountingPeriodAppResponse;
import com.ledger.api.usecase.ledger.dto.PeriodTrialBalanceAppResponse;
import com.ledger.api.usecase.ledger.dto.LedgerAccountAppResponse;
import com.ledger.api.usecase.ledger.dto.LedgerTransactionAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 원장 조회 유스케이스 구현. 트랜잭션 경계가 여기에 있다(읽기 전용). */
@Service
@Transactional(readOnly = true)
public class ReadLedgerUseCaseImpl implements ReadLedgerUseCase {

    private final LedgerService ledgerService;
    private final LedgerPeriodService periodService;

    public ReadLedgerUseCaseImpl(LedgerService ledgerService, LedgerPeriodService periodService) {
        this.ledgerService = ledgerService;
        this.periodService = periodService;
    }

    @Override
    public PageResult<LedgerTransactionAppResponse> readTransactions(String referenceId, String eventType,
                                                                     PageQuery pageQuery) {
        PageResult<LedgerTransaction> page = ledgerService.findTransactions(
                blankToNull(referenceId),
                blankToNull(eventType) == null ? null : LedgerEventType.from(eventType),
                pageQuery);
        List<LedgerTransactionAppResponse> content =
                LedgerTransactionAppResponse.listOf(page.content(), ledgerService::findAccountsById);
        return PageResult.of(content, page.page(), page.size(), page.totalElements());
    }

    @Override
    public List<LedgerAccountAppResponse> readTrialBalance(boolean adjusted) {
        return ledgerService.trialBalance(adjusted).stream().map(LedgerAccountAppResponse::from).toList();
    }

    @Override
    public LedgerAccountAppResponse readMemberAccount(long memberId) {
        return LedgerAccountAppResponse.from(ledgerService.findMemberAccount(memberId));
    }

    @Override
    public LedgerAccountAppResponse readAccount(long accountId) {
        return LedgerAccountAppResponse.from(ledgerService.findAccount(accountId));
    }

    @Override
    public PageResult<AccountEntryAppResponse> readAccountEntries(long accountId, PageQuery pageQuery) {
        return ledgerService.findAccountEntries(accountId, pageQuery).map(AccountEntryAppResponse::from);
    }

    @Override
    public List<AccountingPeriodAppResponse> readClosedPeriods() {
        return periodService.findClosedPeriods().stream().map(AccountingPeriodAppResponse::from).toList();
    }

    @Override
    public PeriodTrialBalanceAppResponse readPeriodTrialBalance(String period) {
        return PeriodTrialBalanceAppResponse.from(periodService.trialBalance(AccountingPeriod.parseMonth(period)));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
