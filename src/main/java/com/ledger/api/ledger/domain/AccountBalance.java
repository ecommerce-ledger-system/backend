package com.ledger.api.ledger.domain;

import java.util.Comparator;
import java.util.Objects;

/** 계정과 그 잔액 */
public record AccountBalance(LedgerAccount account, LedgerBalance balance) {

    /** {@link LedgerAccount#DISPLAY_ORDER} */
    public static final Comparator<AccountBalance> DISPLAY_ORDER =
            Comparator.comparing(AccountBalance::account, LedgerAccount.DISPLAY_ORDER);

    public AccountBalance {
        Objects.requireNonNull(account, "account는 필수입니다.");
        Objects.requireNonNull(balance, "balance는 필수입니다.");
    }
}
