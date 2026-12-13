package com.ledger.api.usecase.member;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.usecase.member.dto.MemberAppResponse;

/**
 * 회원 조회 유스케이스.
 */
public interface ReadMemberUseCase {

    /** 최근 가입 순으로 조회한다. */
    PageResult<MemberAppResponse> readAll(PageQuery pageQuery);

    MemberAppResponse readById(Long id);
}
