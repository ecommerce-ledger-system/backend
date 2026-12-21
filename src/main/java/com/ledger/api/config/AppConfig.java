package com.ledger.api.config;

import com.ledger.api.common.time.OverridableClock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration
@EnableScheduling // 원장 보상 역분개 재시도 (LedgerCompensationScheduler)
public class AppConfig {

    /**
     * 시간 의존성을 주입 가능하게 해 테스트에서 고정 시각을 쓸 수 있도록 한다.
     * 평소에는 실제 시각이고, 개발용 샘플 데이터를 만드는 동안만 그 스레드에서 과거 시각을 쓴다.
     */
    @Bean
    public OverridableClock clock() {
        return new OverridableClock(Clock.systemUTC());
    }
}
