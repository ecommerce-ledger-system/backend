package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.NotFoundException;

/** 없는 계정. 404 로 번역된다. */
public class LedgerAccountNotFoundException extends NotFoundException {

    public LedgerAccountNotFoundException(long accountId) {
        super("계정을 찾을 수 없습니다. id=" + accountId);
    }
}
