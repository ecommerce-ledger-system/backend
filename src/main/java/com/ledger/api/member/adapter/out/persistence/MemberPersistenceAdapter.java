package com.ledger.api.member.adapter.out.persistence;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.member.application.port.out.MemberRepositoryPort;
import com.ledger.api.member.domain.DuplicateEmailException;
import com.ledger.api.member.domain.Member;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 아웃바운드 어댑터 — {@link MemberRepositoryPort}의 JPA 구현.
 * JPA/Spring Data 타입은 이 패키지 밖으로 나가지 않는다.
 */
@Component
public class MemberPersistenceAdapter implements MemberRepositoryPort {

    /** 최근 가입 순. */
    private static final Sort BY_ID_DESC = Sort.by(Sort.Direction.DESC, "id");

    private final MemberJpaRepository jpaRepository;

    MemberPersistenceAdapter(MemberJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Member save(Member member) {
        if (!member.isNew()) {
            throw new IllegalStateException("회원 정보 수정은 지원하지 않습니다. id=" + member.getId());
        }
        try {
            // 유일 제약 위반을 이 자리에서 드러내기 위해 즉시 flush 한다.
            return MemberMapper.toDomain(jpaRepository.saveAndFlush(MemberMapper.toNewEntity(member)));
        } catch (DataIntegrityViolationException e) {
            // 동시 가입으로 existsByEmail 확인을 통과한 경우 uk_member_email 에 걸린다.
            throw new DuplicateEmailException(e);
        }
    }

    @Override
    public Optional<Member> findById(Long id) {
        return jpaRepository.findById(id).map(MemberMapper::toDomain);
    }

    @Override
    public PageResult<Member> findAll(PageQuery pageQuery) {
        Page<MemberJpaEntity> page =
                jpaRepository.findAll(PageRequest.of(pageQuery.page(), pageQuery.size(), BY_ID_DESC));
        return PageResult.of(
                page.getContent().stream().map(MemberMapper::toDomain).toList(),
                pageQuery.page(),
                pageQuery.size(),
                page.getTotalElements()
        );
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpaRepository.existsByEmail(email);
    }

    @Override
    public boolean existsById(Long id) {
        return jpaRepository.existsById(id);
    }

    @Override
    public void deleteAll() {
        jpaRepository.deleteAllInBatch();
    }
}
