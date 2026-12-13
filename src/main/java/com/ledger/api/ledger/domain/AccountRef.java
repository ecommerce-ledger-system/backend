package com.ledger.api.ledger.domain;

import java.util.Objects;

/** 분개가 쓰는 계정: 시스템 계정 또는 회원 계정(회원 예치금). */
public sealed interface AccountRef {

    record System(SystemAccount account) implements AccountRef {
        public System {
            Objects.requireNonNull(account, "account는 필수입니다.");
        }
    }

    record Member(long memberId) implements AccountRef {
    }
}
