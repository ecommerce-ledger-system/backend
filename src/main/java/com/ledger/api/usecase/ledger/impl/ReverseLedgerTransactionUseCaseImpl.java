package com.ledger.api.usecase.ledger.impl;

import com.ledger.api.common.exception.InvalidInputException;
import com.ledger.api.ledger.application.LedgerPostResult;
import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.LedgerTransaction;
import com.ledger.api.usecase.ledger.ReverseLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.dto.LedgerTransactionAppResponse;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppResponse;
import com.ledger.api.usecase.ledger.dto.ReverseLedgerTransactionAppRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 역분개 유스케이스 구현. 트랜잭션 경계가 여기에 있다.
 *
 * <p>API 로 기록할 수 있는 이벤트({@link LedgerEventType#isManual()})의 거래만 되돌린다. 주문 거래는 주문 상태와 함께
 * 움직여야 하므로 주문 상태 변경으로, 마감 분개는 기간 마감 취소로 되돌린다.
 */
@Service
public class ReverseLedgerTransactionUseCaseImpl implements ReverseLedgerTransactionUseCase {

    private final LedgerService ledgerService;

    public ReverseLedgerTransactionUseCaseImpl(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @Override
    @Transactional
    public PostLedgerTransactionAppResponse reverse(ReverseLedgerTransactionAppRequest request) {
        LedgerTransaction original = ledgerService.findTransaction(request.transactionId());
        if (!original.getEventType().isManual()) {
            throw new InvalidInputException("API 로 역분개할 수 있는 거래는 " + LedgerEventType.manualNames()
                    + " 뿐입니다. (" + original.getEventType().name()
                    + ": 주문 거래는 주문 상태 변경, 마감 분개는 기간 마감 취소로 되돌립니다)");
        }
        String memo = request.memo() == null || request.memo().isBlank() ? null : request.memo().trim();
        LedgerPostResult result = ledgerService.reverse(request.transactionId(), request.effectiveAt(), memo);
        LedgerTransactionAppResponse transaction = LedgerTransactionAppResponse
                .listOf(List.of(result.transaction()), ledgerService::findAccountsById).getFirst();
        return new PostLedgerTransactionAppResponse(transaction, result.created());
    }
}
