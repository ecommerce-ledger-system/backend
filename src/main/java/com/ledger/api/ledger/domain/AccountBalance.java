package com.ledger.api.ledger.domain;

import java.util.Comparator;
import java.util.Objects;

/** 계정과 그 잔액 */
public record AccountBalance(LedgerAccount account, LedgerBalance balance) {

    /** 시스템 계정 먼저, 그다음 코드 순 (짧은 코드 먼저) */
    public static final Comparator<AccountBalance> DISPLAY_ORDER = Comparator
            .comparing((AccountBalance a) -> a.account().isMemberAccount())
            .thenComparingInt(a -> a.account().getCode().length())
            .thenComparing(a -> a.account().getCode());

    public AccountBalance {
        Objects.requireNonNull(account, "account는 필수입니다.");
        Objects.requireNonNull(balance, "balance는 필수입니다.");
    }
}
