package com.ledger.api.usecase.ledger;

import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppRequest;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppResponse;

/** 원장 직접 기록 유스케이스: 예치금 충전, 결산 정리 분개. 주문 이벤트는 주문 유스케이스가 기록한다. */
public interface PostLedgerTransactionUseCase {

    PostLedgerTransactionAppResponse post(PostLedgerTransactionAppRequest request);
}
