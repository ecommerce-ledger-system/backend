package com.ledger.api.member.application;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.member.application.port.out.MemberRepositoryPort;
import com.ledger.api.member.domain.DuplicateEmailException;
import com.ledger.api.member.domain.Member;
import com.ledger.api.member.domain.MemberNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Member 도메인 서비스.
 *
 * <p>아웃바운드 포트에만 의존하므로 JPA/H2에 대한 지식은 없다.
 * 트랜잭션을 스스로 열지 않고 {@link Propagation#MANDATORY} 로 유스케이스의 트랜잭션에 참여만 한다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class MemberService {

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);

    private final MemberRepositoryPort repository;
    private final Clock clock;

    public MemberService(MemberRepositoryPort repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * 회원가입. 먼저 중복을 확인하고, 동시 가입으로 확인을 통과한 경우는
     * 저장소의 유일 제약이 {@link DuplicateEmailException} 으로 막는다.
     */
    public Member join(String email) {
        if (repository.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }
        Member saved = repository.save(Member.join(email, Instant.now(clock)));
        log.info("member joined: id={}", saved.getId());
        return saved;
    }

    public PageResult<Member> findAll(PageQuery pageQuery) {
        return repository.findAll(pageQuery);
    }

    /** 회원이 있는지만 본다. 다른 도메인의 유스케이스가 회원 id 를 확인할 때 쓴다. */
    public boolean exists(Long id) {
        return repository.existsById(id);
    }

    public Member findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new MemberNotFoundException(id));
    }

    /** 모든 회원을 지운다. 데모 데이터 초기화에만 쓴다. */
    public void deleteAll() {
        repository.deleteAll();
        log.info("all members deleted");
    }
}
