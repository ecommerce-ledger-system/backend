package com.ledger.api.controller.ledger;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.controller.dto.ErrorWebResponse;
import com.ledger.api.controller.dto.PageWebResponse;
import com.ledger.api.controller.ledger.dto.AccountEntryWebResponse;
import com.ledger.api.controller.ledger.dto.LedgerAccountWebResponse;
import com.ledger.api.controller.ledger.dto.LedgerTransactionWebResponse;
import com.ledger.api.controller.ledger.dto.PostLedgerTransactionWebRequest;
import com.ledger.api.usecase.ledger.PostLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.ReadLedgerUseCase;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 원장 API. 조회와, 예치금 충전·결산 정리 분개 기록. 주문에 따른 원장 기록은 주문 API 가 함께 한다.
 */
@Tag(name = "Ledger", description = "원장 API")
@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {

    private final PostLedgerTransactionUseCase postUseCase;
    private final ReadLedgerUseCase readUseCase;

    public LedgerController(PostLedgerTransactionUseCase postUseCase, ReadLedgerUseCase readUseCase) {
        this.postUseCase = postUseCase;
        this.readUseCase = readUseCase;
    }

    @Operation(summary = "원장 거래 목록", description = "분개 포함, 최신 순. referenceId(예: order:1), eventType(예: ADJUSTING_ENTRY)으로 거를 수 있다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "page/size 범위, 없는 eventType",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping("/transactions")
    public PageWebResponse<LedgerTransactionWebResponse> transactions(
            @Parameter(example = "order:1") @RequestParam(required = false) String referenceId,
            @Parameter(example = "ADJUSTING_ENTRY") @RequestParam(required = false) String eventType,
            @Parameter(description = "페이지 번호(0부터)", example = "0") @RequestParam(required = false) Integer page,
            @Parameter(description = "페이지 크기(1~100, 기본 20)", example = "20") @RequestParam(required = false) Integer size
    ) {
        return PageWebResponse.from(readUseCase.readTransactions(referenceId, eventType, PageQuery.of(page, size)),
                LedgerTransactionWebResponse::from);
    }

    @Operation(summary = "원장 기록 (예치금 충전, 결산 정리 분개)",
            description = "eventType 의 분개 규칙대로 거래와 분개를 기록하고 잔액에 전기한다. "
                    + "처음이면 201, 같은 (eventType, eventId) 가 이미 있으면 기록하지 않고 200 으로 기존 거래를 돌려준다. "
                    + "API 로는 DEPOSIT_CHARGED, ADJUSTING_ENTRY 만 받는다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "기록됨"),
            @ApiResponse(responseCode = "200", description = "이미 기록된 이벤트"),
            @ApiResponse(responseCode = "400", description = "검증 실패, 받지 않는 eventType, 없는 회원, 없는 adjustmentType",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "같은 이벤트가 동시에 기록됨",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping("/transactions")
    public ResponseEntity<LedgerTransactionWebResponse> post(@Valid @RequestBody PostLedgerTransactionWebRequest request) {
        PostLedgerTransactionAppResponse result = postUseCase.post(request.toAppRequest());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(LedgerTransactionWebResponse.from(result.transaction()));
    }

    @Operation(summary = "시산표",
            description = "모든 계정의 차변·대변 합계와 잔액. adjusted=true(기본) 수정 후 시산표, false 면 결산 정리 분개를 뺀 수정 전 시산표")
    @GetMapping("/trial-balance")
    public List<LedgerAccountWebResponse> trialBalance(@RequestParam(defaultValue = "true") boolean adjusted) {
        return readUseCase.readTrialBalance(adjusted).stream().map(LedgerAccountWebResponse::from).toList();
    }

    @Operation(summary = "회원 계정 (예치금)", description = "잔액 포함. 아직 계정이 없으면 404")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "회원 계정이 없음",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping("/accounts/members/{memberId}")
    public LedgerAccountWebResponse memberAccount(@PathVariable long memberId) {
        return LedgerAccountWebResponse.from(readUseCase.readMemberAccount(memberId));
    }

    @Operation(summary = "계정 단건", description = "계정 정보와 잔액. 없으면 404")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "없는 계정",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping("/accounts/{accountId}")
    public LedgerAccountWebResponse account(@PathVariable long accountId) {
        return LedgerAccountWebResponse.from(readUseCase.readAccount(accountId));
    }

    @Operation(summary = "계정별 원장", description = "한 계정의 분개(거래 정보 포함), 최신 순")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "page/size 범위",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "404", description = "없는 계정",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping("/accounts/{accountId}/entries")
    public PageWebResponse<AccountEntryWebResponse> accountEntries(
            @PathVariable long accountId,
            @Parameter(description = "페이지 번호(0부터)", example = "0") @RequestParam(required = false) Integer page,
            @Parameter(description = "페이지 크기(1~100, 기본 20)", example = "20") @RequestParam(required = false) Integer size
    ) {
        return PageWebResponse.from(readUseCase.readAccountEntries(accountId, PageQuery.of(page, size)),
                AccountEntryWebResponse::from);
    }
}
