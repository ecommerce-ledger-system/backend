package com.ledger.api.controller;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.controller.dto.JoinMemberWebRequest;
import com.ledger.api.controller.dto.JoinMemberWebResponse;
import com.ledger.api.controller.dto.MemberWebResponse;
import com.ledger.api.controller.dto.PageWebResponse;
import com.ledger.api.usecase.JoinMemberUseCase;
import com.ledger.api.usecase.ReadMemberUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/**
 * 회원 HTTP 요청을 유스케이스 호출로 번역한다.
 * 유스케이스 인터페이스에만 의존하고 구현체나 도메인 모델은 알지 못한다.
 */
@Tag(name = "Member", description = "회원 API")
@RestController
@RequestMapping("/api/v1/members")
public class MemberController {

    private final JoinMemberUseCase joinMemberUseCase;
    private final ReadMemberUseCase readMemberUseCase;

    public MemberController(JoinMemberUseCase joinMemberUseCase, ReadMemberUseCase readMemberUseCase) {
        this.joinMemberUseCase = joinMemberUseCase;
        this.readMemberUseCase = readMemberUseCase;
    }

    @Operation(summary = "회원가입", description = "발급된 id를 돌려주고, 회원 상세 위치를 Location 헤더로 알려준다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "가입됨"),
            @ApiResponse(responseCode = "400", description = "검증 실패",
                    content = @Content(schema = @Schema(implementation = ErrorResponseSchema.class))),
            @ApiResponse(responseCode = "409", description = "이미 가입된 이메일",
                    content = @Content(schema = @Schema(implementation = ErrorResponseSchema.class)))
    })
    @PostMapping("/join")
    public ResponseEntity<JoinMemberWebResponse> join(@Valid @RequestBody JoinMemberWebRequest request,
                                                      UriComponentsBuilder uriBuilder) {
        JoinMemberWebResponse joined = JoinMemberWebResponse.from(joinMemberUseCase.join(request.toAppRequest()));
        URI location = uriBuilder.path("/api/v1/members/{id}")
                .buildAndExpand(joined.id())
                .toUri();
        return ResponseEntity.created(location).body(joined);
    }

    @Operation(summary = "회원 목록 조회", description = "최근 가입 순으로 페이지 단위로 조회한다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "page/size 값이 범위를 벗어남",
                    content = @Content(schema = @Schema(implementation = ErrorResponseSchema.class)))
    })
    @GetMapping
    public PageWebResponse<MemberWebResponse> list(
            @Parameter(description = "페이지 번호(0부터)", example = "0")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "페이지 크기(1~100, 기본 20)", example = "20")
            @RequestParam(required = false) Integer size
    ) {
        return PageWebResponse.from(readMemberUseCase.readAll(PageQuery.of(page, size)), MemberWebResponse::from);
    }

    @Operation(summary = "회원 상세 조회")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "해당 id 없음",
                    content = @Content(schema = @Schema(implementation = ErrorResponseSchema.class)))
    })
    @GetMapping("/{memberId}")
    public MemberWebResponse get(@PathVariable Long memberId) {
        return MemberWebResponse.from(readMemberUseCase.readById(memberId));
    }

    /**
     * 에러 응답 스키마 노출용. 실제 직렬화는 {@code common.web.ErrorResponse} 가 한다.
     */
    @Schema(name = "ErrorResponse", description = "에러 응답")
    private record ErrorResponseSchema(
            @Schema(example = "2026-12-13T05:51:09.986249Z") String timestamp,
            @Schema(example = "404") int status,
            @Schema(example = "Not Found") String error,
            @Schema(example = "회원을 찾을 수 없습니다. id=99999") String message,
            @Schema(description = "검증 실패 시에만 포함") Object fieldErrors
    ) {
    }
}
