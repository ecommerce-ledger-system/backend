package com.ledger.api.member.application;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.member.application.port.out.MemberRepositoryPort;
import com.ledger.api.member.domain.DuplicateEmailException;
import com.ledger.api.member.domain.Member;
import com.ledger.api.member.domain.MemberNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 도메인 서비스 단위 테스트. 아웃바운드 포트를 인메모리 가짜로 갈아끼워 스프링/DB 없이 돈다.
 */
class MemberServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private FakeMemberRepository repository;
    private MemberService service;

    @BeforeEach
    void setUp() {
        repository = new FakeMemberRepository();
        service = new MemberService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("가입하면 식별자가 채워져 저장된다")
    void join() {
        Member joined = service.join("user@example.com");

        assertThat(joined.getId()).isNotNull();
        assertThat(joined.getCreatedAt()).isEqualTo(NOW);
        assertThat(repository.findById(joined.getId())).isPresent();
    }

    @Test
    @DisplayName("이미 가입된 이메일이면 DuplicateEmailException")
    void duplicateEmail() {
        service.join("user@example.com");

        assertThatThrownBy(() -> service.join("user@example.com"))
                .isInstanceOf(DuplicateEmailException.class);
        assertThat(repository.store).hasSize(1);
    }

    @Test
    @DisplayName("없는 id 조회는 MemberNotFoundException")
    void findByIdNotFound() {
        assertThatThrownBy(() -> service.findById(999L))
                .isInstanceOf(MemberNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("목록은 최근 가입 순으로 페이지 단위로 나온다")
    void findAllPaged() {
        service.join("a@example.com");
        service.join("b@example.com");
        service.join("c@example.com");

        PageResult<Member> first = service.findAll(new PageQuery(0, 2));

        assertThat(first.content()).extracting(Member::getEmail)
                .containsExactly("c@example.com", "b@example.com");
        assertThat(first.totalElements()).isEqualTo(3);
        assertThat(first.totalPages()).isEqualTo(2);
    }

    /** 포트의 인메모리 구현. */
    private static final class FakeMemberRepository implements MemberRepositoryPort {

        @Override
        public void deleteAll() {
            store.clear();
        }

        private final Map<Long, Member> store = new LinkedHashMap<>();
        private final AtomicLong sequence = new AtomicLong();

        @Override
        public Member save(Member member) {
            Member saved = Member.reconstitute(sequence.incrementAndGet(),
                    member.getEmail(), member.getCreatedAt(), member.getUpdatedAt());
            store.put(saved.getId(), saved);
            return saved;
        }

        @Override
        public Optional<Member> findById(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public PageResult<Member> findAll(PageQuery pageQuery) {
            List<Member> sorted = store.values().stream()
                    .sorted(Comparator.comparing(Member::getId).reversed())
                    .toList();
            List<Member> content = sorted.stream()
                    .skip((long) pageQuery.page() * pageQuery.size())
                    .limit(pageQuery.size())
                    .toList();
            return PageResult.of(content, pageQuery.page(), pageQuery.size(), sorted.size());
        }

        @Override
        public boolean existsByEmail(String email) {
            return store.values().stream().anyMatch(m -> m.getEmail().equals(email));
        }

        @Override
        public boolean existsById(Long id) {
            return store.containsKey(id);
        }
    }
}
