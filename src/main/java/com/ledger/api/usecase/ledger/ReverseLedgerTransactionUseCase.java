package com.ledger.api.usecase.ledger;

import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppResponse;
import com.ledger.api.usecase.ledger.dto.ReverseLedgerTransactionAppRequest;

/** 원장 거래 역분개 유스케이스: API 로 기록한 거래(예치금 충전, 결산 정리 분개)만 되돌린다. */
public interface ReverseLedgerTransactionUseCase {

    /** created 가 false 면 이미 역분개되어 있어 그 역분개를 돌려준 것이다. */
    PostLedgerTransactionAppResponse reverse(ReverseLedgerTransactionAppRequest request);
}
