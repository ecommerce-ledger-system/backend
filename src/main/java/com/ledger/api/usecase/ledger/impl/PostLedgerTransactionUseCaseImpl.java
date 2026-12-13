package com.ledger.api.usecase.ledger.impl;

import com.ledger.api.common.exception.InvalidInputException;
import com.ledger.api.ledger.application.LedgerPostCommand;
import com.ledger.api.ledger.application.LedgerPostResult;
import com.ledger.api.ledger.application.LedgerService;
import com.ledger.api.ledger.domain.AdjustmentType;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.PostingInput;
import com.ledger.api.member.application.MemberService;
import com.ledger.api.usecase.ledger.PostLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.dto.LedgerTransactionAppResponse;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppRequest;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 원장 직접 기록 유스케이스 구현. 트랜잭션 경계가 여기에 있다.
 *
 * <p>API 로는 {@link LedgerEventType#isManual()} 인 이벤트(예치금 충전, 결산 정리 분개)만 받는다.
 * 예치금 충전은 회원이 있는지 확인한다(Member).
 */
@Service
public class PostLedgerTransactionUseCaseImpl implements PostLedgerTransactionUseCase {

    private final LedgerService ledgerService;
    private final MemberService memberService;

    public PostLedgerTransactionUseCaseImpl(LedgerService ledgerService, MemberService memberService) {
        this.ledgerService = ledgerService;
        this.memberService = memberService;
    }

    @Override
    @Transactional
    public PostLedgerTransactionAppResponse post(PostLedgerTransactionAppRequest request) {
        LedgerEventType eventType = LedgerEventType.from(request.eventType());
        if (!eventType.isManual()) {
            throw new InvalidInputException("API 로 기록할 수 없는 eventType 입니다. (" + eventType.name()
                    + ", 가능: " + LedgerEventType.manualNames() + ")");
        }
        PostingInput input = PostingInput.of(request.amount());
        if (eventType == LedgerEventType.DEPOSIT_CHARGED && request.memberId() != null) {
            if (!memberService.exists(request.memberId())) {
                throw new InvalidInputException("회원을 찾을 수 없습니다. memberId=" + request.memberId());
            }
            input = input.withMember(request.memberId());
        }
        if (eventType == LedgerEventType.ADJUSTING_ENTRY && request.adjustmentType() != null) {
            input = input.withAdjustment(AdjustmentType.from(request.adjustmentType()));
        }
        String memo = request.memo() == null || request.memo().isBlank() ? null : request.memo().trim();

        LedgerPostResult result = ledgerService.post(new LedgerPostCommand(eventType, request.eventId(),
                request.referenceId(), request.effectiveAt(), input, memo));
        LedgerTransactionAppResponse transaction = LedgerTransactionAppResponse
                .listOf(List.of(result.transaction()), ledgerService::findAccountsById).getFirst();
        return new PostLedgerTransactionAppResponse(transaction, result.created());
    }
}
