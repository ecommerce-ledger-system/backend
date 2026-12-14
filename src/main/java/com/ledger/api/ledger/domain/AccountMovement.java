package com.ledger.api.ledger.domain;

/**
 * 한 계정의 일정 기간 분개 합계.
 *
 * @param debit           차변 합 (결산 정리 분개·마감 분개 포함)
 * @param credit          대변 합 (결산 정리 분개·마감 분개 포함)
 * @param adjustingDebit  그중 결산 정리 분개(ADJUSTING_ENTRY)의 차변 합
 * @param adjustingCredit 그중 결산 정리 분개의 대변 합
 * @param closingDebit    그중 마감 분개(CLOSING_ENTRY)의 차변 합
 * @param closingCredit   그중 마감 분개의 대변 합
 */
public record AccountMovement(long accountId, long debit, long credit, long adjustingDebit, long adjustingCredit,
                              long closingDebit, long closingCredit) {

    public AccountMovement {
        if (debit < 0 || credit < 0 || adjustingDebit < 0 || adjustingCredit < 0 || closingDebit < 0 || closingCredit < 0) {
            throw new IllegalArgumentException("분개 합계는 0 이상이어야 합니다: account_id=" + accountId);
        }
        if (Math.addExact(adjustingDebit, closingDebit) > debit || Math.addExact(adjustingCredit, closingCredit) > credit) {
            throw new IllegalArgumentException("정리·마감 분개 합계가 전체 합계보다 큽니다: account_id=" + accountId);
        }
    }

    public static AccountMovement none(long accountId) {
        return new AccountMovement(accountId, 0, 0, 0, 0, 0, 0);
    }

    /**
     * 한 분개를 이벤트 종류에 따라 나눠 담는다. 역분개는 원 거래의 종류로 센다
     * (결산 정리 분개의 역분개는 정리 분개 몫, 마감 분개의 역분개는 마감 분개 몫).
     *
     * @param reversedEventType 역분개면 원 거래의 종류, 아니면 null
     */
    public static AccountMovement of(long accountId, Direction direction, long amount, LedgerEventType eventType,
                                     LedgerEventType reversedEventType) {
        if (eventType == LedgerEventType.REVERSAL && reversedEventType != null) {
            eventType = reversedEventType;
        }
        long adjusting = eventType == LedgerEventType.ADJUSTING_ENTRY ? amount : 0;
        long closing = eventType == LedgerEventType.CLOSING_ENTRY ? amount : 0;
        return direction == Direction.DEBIT
                ? new AccountMovement(accountId, amount, 0, adjusting, 0, closing, 0)
                : new AccountMovement(accountId, 0, amount, 0, adjusting, 0, closing);
    }

    public AccountMovement plus(AccountMovement other) {
        return new AccountMovement(accountId, Math.addExact(debit, other.debit), Math.addExact(credit, other.credit),
                Math.addExact(adjustingDebit, other.adjustingDebit), Math.addExact(adjustingCredit, other.adjustingCredit),
                Math.addExact(closingDebit, other.closingDebit), Math.addExact(closingCredit, other.closingCredit));
    }
}
