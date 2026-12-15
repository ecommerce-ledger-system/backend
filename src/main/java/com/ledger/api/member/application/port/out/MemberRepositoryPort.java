package com.ledger.api.member.application.port.out;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.member.domain.Member;

import java.util.Optional;

/**
 * 아웃바운드 포트 — 회원 저장소에 요구하는 계약.
 *
 * <p>애플리케이션 계층이 정의하고 영속성 어댑터가 구현한다(의존성 역전).
 * 시그니처에 JPA 타입이 등장하지 않는다.
 */
public interface MemberRepositoryPort {

    /**
     * 저장 후 식별자가 채워진 회원을 돌려준다.
     *
     * @throws com.ledger.api.member.domain.DuplicateEmailException 이메일 유일 제약에 걸린 경우
     */
    Member save(Member member);

    Optional<Member> findById(Long id);

    /** 최근 가입 순(id 내림차순)으로 조회한다. */
    PageResult<Member> findAll(PageQuery pageQuery);

    boolean existsByEmail(String email);

    boolean existsById(Long id);

    /** 모든 회원을 지운다. 데모 데이터 초기화에만 쓴다. */
    void deleteAll();
}
