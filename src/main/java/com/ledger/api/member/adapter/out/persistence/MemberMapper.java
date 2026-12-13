package com.ledger.api.member.adapter.out.persistence;

import com.ledger.api.member.domain.Member;

/**
 * 도메인 모델 ↔ 영속성 엔티티 변환. 어댑터 내부 전용.
 */
final class MemberMapper {

    private MemberMapper() {
    }

    static Member toDomain(MemberJpaEntity entity) {
        return Member.reconstitute(
                entity.getId(),
                entity.getEmail(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    static MemberJpaEntity toNewEntity(Member member) {
        return new MemberJpaEntity(
                null,
                member.getEmail(),
                member.getCreatedAt(),
                member.getUpdatedAt()
        );
    }
}
