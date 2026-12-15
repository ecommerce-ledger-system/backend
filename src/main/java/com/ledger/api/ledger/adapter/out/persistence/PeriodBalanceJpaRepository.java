package com.ledger.api.ledger.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Spring Data JPA 저장소. 어댑터 내부 구현 상세이므로 패키지 밖으로 노출하지 않는다. */
interface PeriodBalanceJpaRepository extends JpaRepository<PeriodBalanceJpaEntity, PeriodBalanceJpaEntity.Key> {

    List<PeriodBalanceJpaEntity> findByPeriodIdOrderByAccountIdAsc(Long periodId);

    /** 마감 취소 때 기간 잔액을 한 문장으로 지운다 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PeriodBalanceJpaEntity b where b.periodId = :periodId")
    int deleteByPeriodId(@Param("periodId") Long periodId);
}
