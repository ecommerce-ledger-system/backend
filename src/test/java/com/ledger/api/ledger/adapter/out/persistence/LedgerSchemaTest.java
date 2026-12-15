package com.ledger.api.ledger.adapter.out.persistence;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** 원장 테이블 스키마 */
@SpringBootTest
class LedgerSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("event_type 은 varchar 다 (DB ENUM 이면 이벤트 종류를 추가했을 때 기존 DB 에 저장하지 못한다)")
    void eventTypeIsVarchar() {
        String type = jdbcTemplate.queryForObject("""
                SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'LEDGER_TRANSACTIONS' AND COLUMN_NAME = 'EVENT_TYPE'
                """, String.class);
        assertThat(type).isEqualTo("CHARACTER VARYING");
    }
}
