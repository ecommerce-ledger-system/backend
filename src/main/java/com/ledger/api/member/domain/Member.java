package com.ledger.api.member.domain;

import com.ledger.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Member 도메인 모델.
 *
 * <p>프레임워크/영속성 기술에 대한 의존이 전혀 없다. JPA 애너테이션도, 스프링 애너테이션도 없다.
 * 영속성 매핑은 어댑터 쪽의 {@code MemberJpaEntity}가 담당한다.
 */
public class Member {

    public static final int MAX_EMAIL_LENGTH = 255;

    /** 형식의 1차 검증은 웹 계층의 {@code @Email} 이 한다. 여기서는 최소한의 모양만 본다. */
    private static final Pattern EMAIL_SHAPE = Pattern.compile("^[^@\\s]+@[^@\\s]+$");

    private final Long id;
    private final String email;
    private final Instant createdAt;
    private final Instant updatedAt;

    private Member(Long id, String email, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.email = requireValidEmail(email);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt은 필수입니다.");
    }

    /** 가입하는 새 회원. id는 영속성 어댑터가 채운다. */
    public static Member join(String email, Instant now) {
        return new Member(null, email, now, now);
    }

    /** 저장소에서 읽어온 상태를 도메인 모델로 되살린다. 어댑터에서만 사용한다. */
    public static Member reconstitute(Long id, String email, Instant createdAt, Instant updatedAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new Member(id, email, createdAt, updatedAt);
    }

    /** 아직 식별자가 없는, 저장 전 상태인지 여부. */
    public boolean isNew() {
        return id == null;
    }

    private static String requireValidEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new InvalidInputException("email은 필수입니다.");
        }
        if (email.length() > MAX_EMAIL_LENGTH) {
            throw new InvalidInputException("email은 " + MAX_EMAIL_LENGTH + "자를 넘을 수 없습니다.");
        }
        if (!EMAIL_SHAPE.matcher(email).matches()) {
            throw new InvalidInputException("email 형식이 올바르지 않습니다.");
        }
        return email;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
