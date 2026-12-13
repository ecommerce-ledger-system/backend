package com.ledger.api.member.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * 영속성 전용 모델. 도메인 모델과 분리돼 있어 테이블 구조가 바뀌어도 매퍼만 고치면 된다.
 */
@Entity
@Table(
        name = "member",
        uniqueConstraints = @UniqueConstraint(name = MemberJpaEntity.UK_EMAIL, columnNames = "email")
)
public class MemberJpaEntity {

    static final String UK_EMAIL = "uk_member_email";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected MemberJpaEntity() {
    }

    MemberJpaEntity(Long id, String email, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.email = email;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    Long getId() {
        return id;
    }

    String getEmail() {
        return email;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
