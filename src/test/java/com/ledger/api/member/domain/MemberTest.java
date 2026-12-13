package com.ledger.api.member.domain;

import com.ledger.api.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    @DisplayName("가입하면 id 없이 생성 시각이 채워진다")
    void join() {
        Member member = Member.join("user@example.com", NOW);

        assertThat(member.isNew()).isTrue();
        assertThat(member.getEmail()).isEqualTo("user@example.com");
        assertThat(member.getCreatedAt()).isEqualTo(NOW);
        assertThat(member.getUpdatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "no-at-sign", "a@b@c", "with space@example.com"})
    @DisplayName("이메일 형식이 아니면 거부한다")
    void rejectsInvalidEmail(String email) {
        assertThatThrownBy(() -> Member.join(email, NOW))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    @DisplayName("이메일이 255자를 넘으면 거부한다")
    void rejectsTooLongEmail() {
        String email = "a".repeat(250) + "@x.com";

        assertThatThrownBy(() -> Member.join(email, NOW))
                .isInstanceOf(InvalidInputException.class)
                .hasMessageContaining("255");
    }

    @Test
    @DisplayName("되살릴 때는 id가 필수다")
    void reconstituteRequiresId() {
        assertThatThrownBy(() -> Member.reconstitute(null, "user@example.com", NOW, NOW))
                .isInstanceOf(NullPointerException.class);
    }
}
