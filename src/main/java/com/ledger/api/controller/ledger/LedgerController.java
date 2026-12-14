package com.ledger.api.controller.ledger;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.controller.dto.ErrorWebResponse;
import com.ledger.api.controller.dto.PageWebResponse;
import com.ledger.api.controller.ledger.dto.AccountEntryWebResponse;
import com.ledger.api.controller.ledger.dto.AccountingPeriodWebResponse;
import com.ledger.api.controller.ledger.dto.LedgerAccountWebResponse;
import com.ledger.api.controller.ledger.dto.LedgerTransactionWebResponse;
import com.ledger.api.controller.ledger.dto.PeriodTrialBalanceWebResponse;
import com.ledger.api.controller.ledger.dto.PostLedgerTransactionWebRequest;
import com.ledger.api.controller.ledger.dto.ReverseLedgerTransactionWebRequest;
import com.ledger.api.usecase.ledger.CloseAccountingPeriodUseCase;
import com.ledger.api.usecase.ledger.PostLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.ReadLedgerUseCase;
import com.ledger.api.usecase.ledger.ReopenAccountingPeriodUseCase;
import com.ledger.api.usecase.ledger.ReverseLedgerTransactionUseCase;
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
    private final CloseAccountingPeriodUseCase closePeriodUseCase;
    private final ReverseLedgerTransactionUseCase reverseUseCase;
    private final ReopenAccountingPeriodUseCase reopenPeriodUseCase;

    public LedgerController(PostLedgerTransactionUseCase postUseCase, ReadLedgerUseCase readUseCase,
                            CloseAccountingPeriodUseCase closePeriodUseCase,
                            ReverseLedgerTransactionUseCase reverseUseCase,
                            ReopenAccountingPeriodUseCase reopenPeriodUseCase) {
        this.postUseCase = postUseCase;
        this.readUseCase = readUseCase;
        this.closePeriodUseCase = closePeriodUseCase;
        this.reverseUseCase = reverseUseCase;
        this.reopenPeriodUseCase = reopenPeriodUseCase;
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

    @Operation(summary = "원장 기록 (예치금 충전, 결산 정리 분개, PG 정산 입금)",
            description = "eventType 의 분개 규칙대로 거래와 분개를 기록하고 잔액에 전기한다. "
                    + "처음이면 201, 같은 (eventType, eventId) 가 이미 있으면 기록하지 않고 200 으로 기존 거래를 돌려준다. "
                    + "API 로는 DEPOSIT_CHARGED, ADJUSTING_ENTRY 와 PG 정산 입금(*_SETTLEMENT_RECEIVED, amount 는 수수료 빼기 전 금액, "
                    + "fee 는 PG 수수료)만 받는다.")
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

    @Operation(summary = "역분개",
            description = "거래의 분개를 차변·대변만 바꿔 같은 금액으로 기록(REVERSAL)해 그 거래를 되돌린다. "
                    + "API 로 기록한 거래(예치금 충전, 결산 정리 분개, PG 정산 입금)만 받는다. 한 거래는 한 번만 역분개되며, "
                    + "처음이면 201, 이미 역분개했으면 200 으로 그 역분개를 돌려준다. 원 거래가 마감된 기간이어도 된다 "
                    + "(역분개의 effectiveAt 은 열린 기간이어야 한다).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "역분개함"),
            @ApiResponse(responseCode = "200", description = "이미 역분개한 거래"),
            @ApiResponse(responseCode = "400", description = "API 로 되돌릴 수 없는 거래 (주문 거래, 마감 분개, 역분개)",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "404", description = "없는 거래",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "effectiveAt 이 마감된 기간, 회원 예치금 부족",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping("/transactions/{transactionId}/reverse")
    public ResponseEntity<LedgerTransactionWebResponse> reverse(
            @PathVariable long transactionId,
            @Valid @RequestBody(required = false) ReverseLedgerTransactionWebRequest request) {
        ReverseLedgerTransactionWebRequest body = request == null ? new ReverseLedgerTransactionWebRequest(null, null) : request;
        PostLedgerTransactionAppResponse result = reverseUseCase.reverse(body.toAppRequest(transactionId));
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(LedgerTransactionWebResponse.from(result.transaction()));
    }

    @Operation(summary = "시산표",
            description = "모든 계정의 차변·대변 합계와 잔액. adjusted=true(기본) 수정 후 시산표, false 면 결산 정리 분개를 뺀 수정 전 시산표")
    @GetMapping("/trial-balance")
    public List<LedgerAccountWebResponse> trialBalance(@RequestParam(defaultValue = "true") boolean adjusted) {
        return readUseCase.readTrialBalance(adjusted).stream().map(LedgerAccountWebResponse::from).toList();
    }

    @Operation(summary = "마감한 회계 기간 목록", description = "한국 시간 기준 월 단위, 최신 순")
    @GetMapping("/periods")
    public List<AccountingPeriodWebResponse> periods() {
        return readUseCase.readClosedPeriods().stream().map(AccountingPeriodWebResponse::from).toList();
    }

    @Operation(summary = "기간 시산표",
            description = "계정별 기초 잔액, 기간 차변·대변 합, 결산 정리 분개 몫, 수정 전·후 기말 잔액. "
                    + "마감된 기간은 저장된 값을, 마감 전 기간은 지금까지 기록된 분개로 계산한 값을 돌려준다. "
                    + "거래는 effectiveAt(한국 시간)이 속한 달로 나눈다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "기간 형식이 틀림 (예: 2026-11)",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @GetMapping("/periods/{period}/trial-balance")
    public PeriodTrialBalanceWebResponse periodTrialBalance(
            @Parameter(example = "2026-11") @PathVariable String period) {
        return PeriodTrialBalanceWebResponse.from(readUseCase.readPeriodTrialBalance(period));
    }

    @Operation(summary = "기간 마감",
            description = "기간의 계정별 잔액을 확정해 저장하고, 이후 effectiveAt 이 이 기간 이전인 원장 기록을 막는다. "
                    + "끝난 기간만, 오래된 것부터 차례로 마감할 수 있다 (거래가 없는 달은 건너뛸 수 있다).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "마감됨. 그 기간 시산표"),
            @ApiResponse(responseCode = "400", description = "기간 형식이 틀림",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "끝나지 않은 기간, 이미 마감된 기간, 앞 기간에 마감 안 된 거래가 있음",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping("/periods/{period}/close")
    public PeriodTrialBalanceWebResponse closePeriod(@Parameter(example = "2026-11") @PathVariable String period) {
        return PeriodTrialBalanceWebResponse.from(closePeriodUseCase.close(period));
    }

    @Operation(summary = "기간 마감 취소",
            description = "가장 최근에 마감한 기간의 마감을 취소한다. 저장한 기간 잔액을 지우고, 마감 분개가 있으면 "
                    + "역분개해 손익 계정 잔액을 되살린다. 그 기간으로 다시 기록할 수 있고, 다시 마감할 수 있다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "마감 취소됨. 다시 열린 그 기간의 시산표"),
            @ApiResponse(responseCode = "400", description = "기간 형식이 틀림",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class))),
            @ApiResponse(responseCode = "409", description = "마감되지 않은 기간, 가장 최근에 마감한 기간이 아님",
                    content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    })
    @PostMapping("/periods/{period}/reopen")
    public PeriodTrialBalanceWebResponse reopenPeriod(@Parameter(example = "2026-11") @PathVariable String period) {
        return PeriodTrialBalanceWebResponse.from(reopenPeriodUseCase.reopen(period));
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
