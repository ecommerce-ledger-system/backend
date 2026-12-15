package com.ledger.api.usecase.demo.dto;

import java.time.Instant;

/**
 * 데모 데이터 생성 결과.
 *
 * @param from               데이터 시작 시각 (지난달 1일 00:00, 한국 시간)
 * @param to                 데이터 끝 시각 (생성한 시각)
 * @param ledgerTransactions 원장 거래 수 (주문이 만든 것 포함)
 * @param failures           실패한 사건 수. 0 이 아니면 로그를 본다
 */
public record DemoDataAppResponse(
        Instant from,
        Instant to,
        int members,
        int orders,
        long ledgerTransactions,
        int failures
) {
}
