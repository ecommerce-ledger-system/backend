package com.ledger.api.controller.demo.dto;

import com.ledger.api.usecase.demo.dto.DemoDataAppResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "데모 데이터 생성 결과")
public record DemoDataWebResponse(
        @Schema(description = "데이터 시작 시각 (지난달 1일 00:00, 한국 시간)", example = "2026-10-31T15:00:00Z")
        Instant from,

        @Schema(description = "데이터 끝 시각 (생성한 시각)", example = "2026-12-15T01:25:15Z")
        Instant to,

        @Schema(description = "만든 회원 수", example = "10")
        int members,

        @Schema(description = "만든 주문 수", example = "87")
        int orders,

        @Schema(description = "원장 거래 수 (주문이 만든 것 포함)", example = "262")
        long ledgerTransactions,

        @Schema(description = "실패한 사건 수. 0 이 아니면 서버 로그를 본다", example = "0")
        int failures
) {
    public static DemoDataWebResponse from(DemoDataAppResponse response) {
        return new DemoDataWebResponse(response.from(), response.to(), response.members(), response.orders(),
                response.ledgerTransactions(), response.failures());
    }
}
