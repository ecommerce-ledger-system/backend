package com.ledger.api.usecase;

import com.ledger.api.usecase.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.dto.MemberAppResponse;

/**
 * 회원가입 유스케이스. 컨트롤러는 이 인터페이스에만 의존하고 구현체는 알지 못한다.
 */
public interface JoinMemberUseCase {

    MemberAppResponse join(JoinMemberAppRequest request);
}
