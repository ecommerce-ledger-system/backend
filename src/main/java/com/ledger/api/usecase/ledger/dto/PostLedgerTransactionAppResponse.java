package com.ledger.api.usecase.ledger.dto;

/** @param created false 면 같은 이벤트가 이미 있어 기존 거래를 돌려준 것이다 */
public record PostLedgerTransactionAppResponse(LedgerTransactionAppResponse transaction, boolean created) {
}
