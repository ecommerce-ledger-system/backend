package com.ledger.api.usecase.member;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.member.domain.Member;
import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.member.dto.MemberAppResponse;
import com.ledger.api.usecase.member.impl.JoinMemberUseCaseImpl;
import com.ledger.api.usecase.member.impl.ReadMemberUseCaseImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 유스케이스 구현체가 도메인 서비스로 위임하고 AppResponse로 변환하는지 확인한다.
 */
class MemberUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private MemberService memberService;
    private LedgerService ledgerService;

    @BeforeEach
    void setUp() {
        memberService = mock(MemberService.class);
        ledgerService = mock(LedgerService.class);
    }

    private static Member sample(long id) {
        return Member.reconstitute(id, "user" + id + "@example.com", NOW, NOW);
    }

    @Test
    @DisplayName("가입 유스케이스는 회원과 회원 예치금 계정을 만들고 AppResponse로 변환한다")
    void join() {
        when(memberService.join("user1@example.com")).thenReturn(sample(1L));

        MemberAppResponse response = new JoinMemberUseCaseImpl(memberService, ledgerService)
                .join(new JoinMemberAppRequest("user1@example.com"));

        verify(memberService).join("user1@example.com");
        verify(ledgerService).registerMemberAccount(1L);
        assertThat(response).isEqualTo(new MemberAppResponse(1L, "user1@example.com", NOW, NOW));
    }

    @Test
    @DisplayName("조회 유스케이스는 단건/목록 모두 AppResponse로 변환한다")
    void read() {
        PageQuery query = PageQuery.first();
        when(memberService.findById(2L)).thenReturn(sample(2L));
        when(memberService.findAll(query)).thenReturn(PageResult.of(List.of(sample(2L), sample(1L)), 0, 20, 2));

        ReadMemberUseCase useCase = new ReadMemberUseCaseImpl(memberService);

        assertThat(useCase.readById(2L).email()).isEqualTo("user2@example.com");
        assertThat(useCase.readAll(query).content()).extracting(MemberAppResponse::id).containsExactly(2L, 1L);
    }
}
