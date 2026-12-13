package com.ledger.api.controller.order;

import com.ledger.api.controller.dto.ErrorWebResponse;
import com.ledger.api.controller.order.dto.ChangeOrderStatusWebRequest;
import com.ledger.api.controller.order.dto.CreateOrderWebRequest;
import com.ledger.api.controller.order.dto.CreateOrderWebResponse;
import com.ledger.api.controller.order.dto.OrderStatusWebResponse;
import com.ledger.api.usecase.order.ChangeOrderStatusUseCase;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 주문 쓰기 HTTP 요청을 유스케이스 호출로 번역한다.
 *
 * <p>인증이 없으므로 요청한 회원은 {@value #MEMBER_ID_HEADER} 헤더로 받는다.
 */
@Tag(name = "Order", description = "주문 API")
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    /** 요청한 회원 id. 인증이 없어 호출자가 직접 보낸다. */
    public static final String MEMBER_ID_HEADER = "X-Member-Id";

    private final CreateOrderUseCase createOrderUseCase;
    private final ChangeOrderStatusUseCase changeOrderStatusUseCase;

    public OrderController(CreateOrderUseCase createOrderUseCase, ChangeOrderStatusUseCase changeOrderStatusUseCase) {
        this.createOrderUseCase = createOrderUseCase;
        this.changeOrderStatusUseCase = changeOrderStatusUseCase;
    }

    @Operation(summary = "주문 생성",
            description = "요청한 회원이 구매자. 저장 금액 = 예치금(depositAmount) + 결제 총액(totalAmount), "
                    + "수수료 = 저장 금액의 10%(버림), amount = 저장 금액 - 수수료")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "주문됨"),
            @ApiResponse(responseCode = "400", description = "검증 실패, 자기 자신에게 주문, 없는 판매자, X-Member-Id 누락",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "예치금 잔액 부족",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateOrderWebResponse create(
            @Parameter(description = "요청한 회원 id (구매자)", example = "1")
            @RequestHeader(MEMBER_ID_HEADER) Long memberId,
            @Valid @RequestBody CreateOrderWebRequest request
    ) {
        return CreateOrderWebResponse.from(createOrderUseCase.create(request.toAppRequest(memberId)));
    }

    @Operation(summary = "주문 상태 변경",
            description = "결제·취소·구매확정·반품요청은 구매자, 상품준비·배송·배송완료·반품완료는 판매자. 결제완료·취소·구매확정은 원장에도 같은 트랜잭션으로 기록한다")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "변경됨"),
            @ApiResponse(responseCode = "400", description = "검증 실패, 없는 상태 이름, X-Member-Id 누락",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "403", description = "주문 당사자가 아니거나 그 전이를 할 수 없는 입장",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "404", description = "없는 주문",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "현재 상태에서 갈 수 없는 상태, 또는 동시 변경",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping("/{orderNo}/status")
    public OrderStatusWebResponse changeStatus(
            @Parameter(description = "요청한 회원 id (구매자 또는 판매자)", example = "1")
            @RequestHeader(MEMBER_ID_HEADER) Long memberId,
            @PathVariable Long orderNo,
            @Valid @RequestBody ChangeOrderStatusWebRequest request
    ) {
        return OrderStatusWebResponse.from(
                changeOrderStatusUseCase.changeStatus(request.toAppRequest(orderNo, memberId)));
    }
}
