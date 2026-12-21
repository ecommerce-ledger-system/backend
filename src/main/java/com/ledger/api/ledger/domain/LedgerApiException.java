package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.BusinessException;
import com.ledger.api.common.exception.ErrorCode;

/**
 * 원장 서비스(ledger-api)가 요청을 거절했거나 응답하지 못했다.
 *
 * <p>ledger-api 가 돌려준 오류(예치금 부족 409, 마감된 기간 409, 없는 거래 404 ...)는 같은 분류와 메시지로 다시 던져,
 * 한 앱이던 때와 같은 응답이 클라이언트에 간다. 연결할 수 없으면 503 이다.
 */
public class LedgerApiException extends BusinessException {

    public LedgerApiException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public LedgerApiException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }

    public static LedgerApiException unavailable(Throwable cause) {
        return new LedgerApiException(ErrorCode.UNAVAILABLE,
                "원장 서비스(ledger-api)에 연결할 수 없습니다. 잠시 후 다시 시도하세요.", cause);
    }
}
