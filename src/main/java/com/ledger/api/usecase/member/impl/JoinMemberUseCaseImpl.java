package com.ledger.api.usecase.member.impl;

import com.ledger.api.member.application.MemberService;
import com.ledger.api.usecase.member.JoinMemberUseCase;
import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.member.dto.MemberAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원가입 유스케이스 구현. 트랜잭션 경계가 여기에 있다.
 */
@Service
public class JoinMemberUseCaseImpl implements JoinMemberUseCase {

    private final MemberService memberService;

    public JoinMemberUseCaseImpl(MemberService memberService) {
        this.memberService = memberService;
    }

    @Override
    @Transactional
    public MemberAppResponse join(JoinMemberAppRequest request) {
        return MemberAppResponse.from(memberService.join(request.email()));
    }
}
