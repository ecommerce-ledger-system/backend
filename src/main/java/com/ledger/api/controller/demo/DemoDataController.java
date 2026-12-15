package com.ledger.api.controller.demo;

import com.ledger.api.controller.demo.dto.DemoDataWebResponse;
import com.ledger.api.controller.dto.ErrorWebResponse;
import com.ledger.api.usecase.demo.DemoDataUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개발·시연용 데모 데이터. 인증이 없으므로 {@code app.demo-data.enabled=true} 일 때만 등록된다.
 */
@Tag(name = "Admin", description = "관리자 조회 API")
@RestController
@RequestMapping("/api/v1/admin/demo-data")
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoDataController {

    private final DemoDataUseCase demoDataUseCase;

    public DemoDataController(DemoDataUseCase demoDataUseCase) {
        this.demoDataUseCase = demoDataUseCase;
    }

    @Operation(summary = "데모 데이터 생성",
            description = "지난달 1일 00:00(한국 시간)부터 지금까지의 회원, 예치금 충전, 주문(결제수단·예치금 사용·취소·배송·구매확정·반품), "
                    + "PG 정산 입금(결제일 +2일), 지난달 말 PG 수수료 미지급비용 계상을 실제 유스케이스로 그 시각에 기록한다. "
                    + "기간 마감은 하지 않는다. 데이터가 하나도 없을 때만 만들 수 있다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "생성 완료"),
            @ApiResponse(responseCode = "409", description = "이미 데이터가 있음, 또는 생성·삭제가 진행 중",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DemoDataWebResponse generate() {
        return DemoDataWebResponse.from(demoDataUseCase.generate());
    }

    @Operation(summary = "전체 데이터 초기화",
            description = "회원, 주문·이력, 원장 거래·분개, 회원 예치금 계정, 마감 기간을 모두 지우고 시스템 계정 잔액을 0 으로 되돌린다. "
                    + "데모 데이터만이 아니라 API 로 넣은 데이터도 함께 지워진다. 시스템 계정은 남는다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "초기화 완료"),
            @ApiResponse(responseCode = "409", description = "생성·삭제가 진행 중",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAll() {
        demoDataUseCase.deleteAll();
    }
}
