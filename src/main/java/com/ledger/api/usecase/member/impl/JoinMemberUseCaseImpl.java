package com.ledger.api.usecase.member.impl;

import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.member.domain.Member;
import com.ledger.api.usecase.member.JoinMemberUseCase;
import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.member.dto.MemberAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원가입 유스케이스 구현. 트랜잭션 경계가 여기에 있다.
 *
 * <p>회원을 저장한 뒤 커밋 전에 원장 서비스(ledger-api)에 회원 예치금 계정을 만든다. 원장이 응답하지 않으면 가입도 롤백된다.
 */
@Service
public class JoinMemberUseCaseImpl implements JoinMemberUseCase {

    private final MemberService memberService;
    private final LedgerService ledgerService;

    public JoinMemberUseCaseImpl(MemberService memberService, LedgerService ledgerService) {
        this.memberService = memberService;
        this.ledgerService = ledgerService;
    }

    @Override
    @Transactional
    public MemberAppResponse join(JoinMemberAppRequest request) {
        Member member = memberService.join(request.email());
        ledgerService.registerMemberAccount(member.getId());
        return MemberAppResponse.from(member);
    }
}
