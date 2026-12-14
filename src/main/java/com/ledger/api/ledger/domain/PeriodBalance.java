package com.ledger.api.ledger.domain;

/**
 * 한 기간 한 계정의 잔액 (period_balances). 잔액은 계정의 정상 잔액 방향 기준이다.
 *
 * <p>closingBalance = openingBalance + 이 기간 분개의 잔액 변화. 다음 기간의 openingBalance 가 된다.
 * 손익 계정도 기간마다 0 에서 다시 시작하지 않는다 (마감 분개가 생기면 그 분개가 손익 계정을 0 으로 만든다).
 *
 * @param openingBalance  기초 잔액 (직전 마감 기간의 closingBalance, 없으면 0)
 * @param periodDebit     이 기간 차변 합 (결산 정리 분개 포함)
 * @param periodCredit    이 기간 대변 합 (결산 정리 분개 포함)
 * @param adjustingDebit  그중 결산 정리 분개의 차변 합
 * @param adjustingCredit 그중 결산 정리 분개의 대변 합
 * @param closingBalance  기말 잔액 (수정 후)
 */
public record PeriodBalance(
        long accountId,
        long openingBalance,
        long periodDebit,
        long periodCredit,
        long adjustingDebit,
        long adjustingCredit,
        long closingBalance
) {

    public PeriodBalance {
        // 합계 규칙은 AccountMovement 와 같다.
        new AccountMovement(accountId, periodDebit, periodCredit, adjustingDebit, adjustingCredit);
    }

    /** 기초 잔액에 이 기간 분개를 더한 잔액 */
    public static PeriodBalance of(LedgerAccount account, long openingBalance, AccountMovement movement) {
        if (account.getId() == null || account.getId() != movement.accountId()) {
            throw new IllegalArgumentException("다른 계정의 분개 합계입니다: account=" + account.getId()
                    + ", movement=" + movement.accountId());
        }
        long closing = Math.addExact(openingBalance, account.balanceChange(movement.debit(), movement.credit()));
        return new PeriodBalance(account.getId(), openingBalance, movement.debit(), movement.credit(),
                movement.adjustingDebit(), movement.adjustingCredit(), closing);
    }

    /** 기초 잔액도 없고 이 기간 분개도 없다. 저장하지 않는다 (행이 없으면 모두 0 이다). */
    public boolean isEmpty() {
        return openingBalance == 0 && periodDebit == 0 && periodCredit == 0;
    }
}
