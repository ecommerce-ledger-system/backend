package com.ledger.api.order.domain;

/**
 * 수수료 = 저장 금액(예치금 + 결제 금액)의 10%, 원 미만 버림. 항상 {@code amount + fee == total}.
 *
 * <p>요율이 바뀌어도 기존 주문은 저장된 fee 를 쓰므로 영향이 없다. 요율 변경은 코드 배포로 다룬다.
 */
public final class FeePolicy {

    public static final long RATE_PERCENT = 10L;

    private FeePolicy() {
    }

    public static FeeBreakdown calculate(long total) {
        if (total <= 0) {
            throw new IllegalArgumentException("결제 금액은 0보다 커야 합니다.");
        }
        // total * 10 은 Long.MAX_VALUE / 10 을 넘으면 넘치므로 나눗셈을 먼저 한다 (양수에서 결과는 같다).
        long fee = total / 100 * RATE_PERCENT + total % 100 * RATE_PERCENT / 100;
        return new FeeBreakdown(total - fee, fee);
    }

    /**
     * @param amount 수수료를 뺀 금액 (orders.amount)
     * @param fee    수수료 (orders.fee)
     */
    public record FeeBreakdown(long amount, long fee) {
    }
}
