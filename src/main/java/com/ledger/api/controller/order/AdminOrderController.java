package com.ledger.api.controller.order;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.controller.dto.ErrorWebResponse;
import com.ledger.api.controller.dto.PageWebResponse;
import com.ledger.api.controller.order.dto.OrderHistoryWebResponse;
import com.ledger.api.controller.order.dto.OrderWebResponse;
import com.ledger.api.usecase.order.ReadOrderUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자용 주문 조회. 인증이 없으므로 누구나 부를 수 있다.
 */
@Tag(name = "Admin", description = "관리자 조회 API")
@RestController
@RequestMapping("/api/v1/admin/orders")
public class AdminOrderController {

    private final ReadOrderUseCase readOrderUseCase;

    public AdminOrderController(ReadOrderUseCase readOrderUseCase) {
        this.readOrderUseCase = readOrderUseCase;
    }

    @Operation(summary = "전체 주문 목록", description = "최근 주문 순으로 페이지 단위로 조회한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "page/size 값이 범위를 벗어남",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping
    public PageWebResponse<OrderWebResponse> list(
            @Parameter(description = "페이지 번호(0부터)", example = "0")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "페이지 크기(1~100, 기본 20)", example = "20")
            @RequestParam(required = false) Integer size
    ) {
        return PageWebResponse.from(readOrderUseCase.readAll(PageQuery.of(page, size)), OrderWebResponse::from);
    }

    @Operation(summary = "전체 주문 변경 이력", description = "최신 순으로 페이지 단위로 조회한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "page/size 값이 범위를 벗어남",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping("/histories")
    public PageWebResponse<OrderHistoryWebResponse> histories(
            @Parameter(description = "페이지 번호(0부터)", example = "0")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "페이지 크기(1~100, 기본 20)", example = "20")
            @RequestParam(required = false) Integer size
    ) {
        return PageWebResponse.from(readOrderUseCase.readAllHistories(PageQuery.of(page, size)),
                OrderHistoryWebResponse::from);
    }
}
