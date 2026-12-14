package com.ledger.api.ledger.domain;

import java.time.Instant;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 기간 시산표.
 *
 * @param closed   마감된 기간이면 true. 저장된 기간 잔액이거나, 마감된 기간 사이의 거래 없는 달이다
 * @param closedAt 마감한 시각. 저장된 기간이 아니면 null
 * @param accounts 기초 잔액이나 이 기간 분개가 있는 계정만. 시스템 계정 먼저, 코드 순
 */
public record PeriodTrialBalance(YearMonth month, boolean closed, Instant closedAt, List<Line> accounts) {

    public PeriodTrialBalance {
        Objects.requireNonNull(month, "month는 필수입니다.");
        accounts = accounts.stream().sorted(Comparator.comparing(Line::account, LedgerAccount.DISPLAY_ORDER)).toList();
    }

    public Instant startAt() {
        return AccountingPeriod.startOf(month);
    }

    public Instant endAt() {
        return AccountingPeriod.endOf(month);
    }

    /** 계정과 그 기간 잔액 */
    public record Line(LedgerAccount account, PeriodBalance balance) {

        public Line {
            Objects.requireNonNull(account, "account는 필수입니다.");
            Objects.requireNonNull(balance, "balance는 필수입니다.");
        }

        /** 결산 정리 분개를 뺀 기말 잔액 (수정 전 시산표) */
        public long unadjustedClosingBalance() {
            return balance.closingBalance() - account.balanceChange(balance.adjustingDebit(), balance.adjustingCredit());
        }
    }
}
