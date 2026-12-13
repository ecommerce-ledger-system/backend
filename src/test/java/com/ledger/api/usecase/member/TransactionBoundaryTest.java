package com.ledger.api.usecase.member;

import com.ledger.api.member.application.MemberService;
import com.ledger.api.member.domain.DuplicateEmailException;
import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.member.dto.MemberAppResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 트랜잭션 경계가 유스케이스 계층에 있는지 검증한다.
 *
 * <p>도메인 서비스는 {@code Propagation.MANDATORY} 라 스스로 트랜잭션을 열지 않는다.
 */
@SpringBootTest
class TransactionBoundaryTest {

    @Autowired
    private MemberService memberService;

    @Autowired
    private JoinMemberUseCase joinMemberUseCase;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetStore() {
        jdbcTemplate.update("DELETE FROM member");
    }

    private int memberCount() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM member", Integer.class);
    }

    @Test
    @DisplayName("트랜잭션 없이 도메인 서비스를 직접 부르면 예외가 난다")
    void domainServiceRequiresCallerTransaction() {
        assertThatThrownBy(() -> memberService.join("outside@example.com"))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(memberCount()).isZero();
    }

    @Test
    @DisplayName("유스케이스를 통하면 경계가 열리므로 정상 동작한다")
    void useCaseOpensTransaction() {
        MemberAppResponse joined = joinMemberUseCase.join(new JoinMemberAppRequest("user@example.com"));

        assertThat(joined.id()).isNotNull();
        assertThat(memberCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("한 경계 안의 여러 쓰기는 중간에 실패하면 함께 롤백된다")
    void writesInOneBoundaryRollBackTogether() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> tx.execute(status -> {
            memberService.join("first@example.com");
            memberService.join("second@example.com");
            throw new IllegalStateException("의도적 실패");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(memberCount()).isZero();
    }

    @Test
    @DisplayName("중복 이메일로 실패한 가입은 아무것도 남기지 않는다")
    void duplicateJoinLeavesSingleRow() {
        joinMemberUseCase.join(new JoinMemberAppRequest("dup@example.com"));

        assertThatThrownBy(() -> joinMemberUseCase.join(new JoinMemberAppRequest("dup@example.com")))
                .isInstanceOf(DuplicateEmailException.class);

        assertThat(memberCount()).isEqualTo(1);
    }
}
