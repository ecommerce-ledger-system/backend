package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.InvalidInputException;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 결산 정리 분개(ADJUSTING_ENTRY) 종류. 차변 {@link #debit()} / 대변 {@link #credit()}, 같은 금액.
 * 수정 전 시산표에 빠진 발생주의 항목과 가치 변동을 결산 때 추가로 기록한다.
 */
public enum AdjustmentType {
    /** 발생했지만 아직 못 받은 수익 (예: 구매확정 전 주문의 수수료) */
    ACCRUED_REVENUE("미수수익 계상", SystemAccount.ACCRUED_REVENUE, SystemAccount.FEE_REVENUE),
    /** 발생했지만 아직 안 낸 비용 (예: 이번 달 PG 수수료, 청구는 다음 달) */
    ACCRUED_EXPENSE("미지급비용 계상", SystemAccount.COMMISSION_EXPENSE, SystemAccount.ACCRUED_EXPENSE),
    /** 비용으로 낸 금액 중 다음 기간 몫 */
    PREPAID_EXPENSE("선급비용 정리", SystemAccount.PREPAID_EXPENSE, SystemAccount.COMMISSION_EXPENSE),
    /** 수익으로 받은 금액 중 다음 기간 몫 */
    UNEARNED_REVENUE("선수수익 정리", SystemAccount.FEE_REVENUE, SystemAccount.UNEARNED_REVENUE),
    /** 미수금 중 못 받을 것으로 보는 금액 */
    BAD_DEBT_ALLOWANCE("대손충당금 설정", SystemAccount.BAD_DEBT_EXPENSE, SystemAccount.BAD_DEBT_ALLOWANCE);

    private final String label;
    private final SystemAccount debit;
    private final SystemAccount credit;

    AdjustmentType(String label, SystemAccount debit, SystemAccount credit) {
        this.label = label;
        this.debit = debit;
        this.credit = credit;
    }

    /** 이름으로 찾는다. 없으면 {@link InvalidInputException}. */
    public static AdjustmentType from(String name) {
        return Arrays.stream(values()).filter(t -> t.name().equals(name)).findFirst()
                .orElseThrow(() -> new InvalidInputException("지원하지 않는 adjustmentType 입니다. (" + name + ", 가능: "
                        + Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", ")) + ")"));
    }

    public String label() {
        return label;
    }

    public SystemAccount debit() {
        return debit;
    }

    public SystemAccount credit() {
        return credit;
    }
}
