package com.ledger.api.ledger.application;

import com.ledger.api.ledger.domain.LedgerTransaction;

/** @param created false 면 같은 이벤트가 이미 기록되어 있어 아무것도 쓰지 않았다 */
public record LedgerPostResult(LedgerTransaction transaction, boolean created) {
}
