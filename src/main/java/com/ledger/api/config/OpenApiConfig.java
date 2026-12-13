package com.ledger.api.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ledgerOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Ledger API")
                .version("v1")
                .description("""
                        회원(Member)·주문(Order) API.

                        구조와 설계 규칙은 저장소 루트의 architecture.md 를 참고한다.
                        요청/응답은 WebRequest → AppRequest → 도메인 → AppResponse → WebResponse 순으로 변환된다.
                        """)
                .license(new License().name("Unlicensed")));
    }
}
