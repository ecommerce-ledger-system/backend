package com.ledger.api.ledger.domain;

/**
 * 원장이 기록한 이벤트의 거래 id.
 *
 * @param created false 면 같은 이벤트가 이미 있어 원장이 기존 거래를 돌려준 것이다 (이번 요청이 만든 거래가 아니므로 보상하지 않는다)
 */
public record RecordedLedgerEvent(String eventType, String eventId, long transactionId, boolean created) {
}
