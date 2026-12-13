package com.ledger.api.usecase.member.impl;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.usecase.member.ReadMemberUseCase;
import com.ledger.api.usecase.member.dto.MemberAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 조회 유스케이스 구현. 트랜잭션 경계가 여기에 있다(읽기 전용).
 */
@Service
@Transactional(readOnly = true)
public class ReadMemberUseCaseImpl implements ReadMemberUseCase {

    private final MemberService memberService;

    public ReadMemberUseCaseImpl(MemberService memberService) {
        this.memberService = memberService;
    }

    @Override
    public PageResult<MemberAppResponse> readAll(PageQuery pageQuery) {
        return memberService.findAll(pageQuery).map(MemberAppResponse::from);
    }

    @Override
    public MemberAppResponse readById(Long id) {
        return MemberAppResponse.from(memberService.findById(id));
    }
}
