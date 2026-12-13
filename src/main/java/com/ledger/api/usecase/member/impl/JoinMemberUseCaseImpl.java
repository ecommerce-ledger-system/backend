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
 * 회원가입 유스케이스 구현. 트랜잭션 경계가 여기에 있다 — 회원과 회원 예치금 계정(Ledger)이 함께 만들어진다.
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
        ledgerService.ensureMemberAccount(member.getId());
        return MemberAppResponse.from(member);
    }
}
