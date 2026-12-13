package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.InvalidInputException;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static com.ledger.api.ledger.domain.Posting.credit;
import static com.ledger.api.ledger.domain.Posting.debit;
import static com.ledger.api.ledger.domain.SystemAccount.BANK_TRANSFER_RECEIVABLE;
import static com.ledger.api.ledger.domain.SystemAccount.CARD_RECEIVABLE;
import static com.ledger.api.ledger.domain.SystemAccount.DEPOSIT_RESERVATION;
import static com.ledger.api.ledger.domain.SystemAccount.FEE_REVENUE;
import static com.ledger.api.ledger.domain.SystemAccount.MOBILE_RECEIVABLE;
import static com.ledger.api.ledger.domain.SystemAccount.ORDER_PAYMENT_HOLDING;
import static com.ledger.api.ledger.domain.SystemAccount.ORDINARY_DEPOSIT;

/**
 * 원장에 기록하는 업무 이벤트와 분개 규칙. 계정과 차변·대변은 원장이 정한다 (부르는 쪽은 값만 넘긴다).
 * 모든 규칙은 차변 합 = 대변 합이다.
 *
 * <p>{@link #isManual()} 인 이벤트만 API 로 직접 기록할 수 있다. 나머지는 주문 유스케이스가 주문과 같은 트랜잭션에서 기록한다.
 */
public enum LedgerEventType {

    /** 신용카드 결제완료: 카드 매출채권(1111) 차변 / 주문결제보관금(2100) 대변 */
    CREDIT_CARD_PAYMENT_COMPLETED(false) {
        @Override
        public List<Posting> postings(PostingInput input) {
            return paymentCompleted(CARD_RECEIVABLE, input.amount());
        }
    },

    /** 계좌이체 결제완료: 계좌이체 미수금(1120) 차변 / 주문결제보관금(2100) 대변 */
    BANK_TRANSFER_PAYMENT_COMPLETED(false) {
        @Override
        public List<Posting> postings(PostingInput input) {
            return paymentCompleted(BANK_TRANSFER_RECEIVABLE, input.amount());
        }
    },

    /** 휴대폰 결제완료: 휴대폰 결제 미수금(1130) 차변 / 주문결제보관금(2100) 대변 */
    MOBILE_PAYMENT_COMPLETED(false) {
        @Override
        public List<Posting> postings(PostingInput input) {
            return paymentCompleted(MOBILE_RECEIVABLE, input.amount());
        }
    },

    /** 카드 결제 후 취소 (승인 취소): 결제완료의 역분개 */
    CREDIT_CARD_PAYMENT_CANCELLED(false) {
        @Override
        public List<Posting> postings(PostingInput input) {
            return paymentReversed(CARD_RECEIVABLE, input.amount());
        }
    },

    /** 휴대폰 결제 후 취소: 결제완료의 역분개 */
    MOBILE_PAYMENT_CANCELLED(false) {
        @Override
        public List<Posting> postings(PostingInput input) {
            return paymentReversed(MOBILE_RECEIVABLE, input.amount());
        }
    },

    /**
     * 계좌이체 결제 후 취소: 송금으로 돌려주지 않고 구매자 회원 예치금으로 넣는다.
     * 주문결제보관금(2100) 차변 / 회원 예치금(구매자) 대변
     */
    BANK_TRANSFER_PAYMENT_CANCELLED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireBuyer(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return List.of(
                    debit(system(ORDER_PAYMENT_HOLDING), input.amount()),
                    credit(new AccountRef.Member(input.buyerId()), input.amount()));
        }
    },

    /**
     * 구매확정: 주문결제보관금(2100) 차변 저장 금액 /
     * 회원 예치금(판매자) 대변 저장 금액 - 수수료, 판매수수료 수익(4100) 대변 수수료 (0원이면 생략)
     */
    PURCHASE_CONFIRMED(false) {
        @Override
        public String validate(PostingInput input) {
            if (input.sellerId() == null) {
                return "sellerId 가 필요합니다.";
            }
            if (input.fee() == null) {
                return "fee 가 필요합니다.";
            }
            if (input.fee() < 0 || input.fee() >= input.amount()) {
                return "fee 는 0 이상, amount 보다 작아야 합니다.";
            }
            return null;
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            long fee = input.fee();
            Posting holding = debit(system(ORDER_PAYMENT_HOLDING), input.amount());
            Posting seller = credit(new AccountRef.Member(input.sellerId()), input.amount() - fee);
            return fee > 0
                    ? List.of(holding, seller, credit(system(FEE_REVENUE), fee))
                    : List.of(holding, seller);
        }
    },

    /** 예치금 충전: 회원이 회사 보통예금으로 입금한 돈. 보통예금(1100) 차변 / 회원 예치금(충전 회원) 대변 */
    DEPOSIT_CHARGED(true) {
        @Override
        public String validate(PostingInput input) {
            return input.memberId() == null ? "memberId 가 필요합니다." : null;
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return List.of(
                    debit(system(ORDINARY_DEPOSIT), input.amount()),
                    credit(new AccountRef.Member(input.memberId()), input.amount()));
        }
    },

    /** 예치금 사용 예약 (예치금을 쓴 주문 생성): 회원 예치금(구매자) 차변 / 예치금 결제 예약금(2110) 대변. 모자라면 기록하지 않는다 */
    DEPOSIT_RESERVED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireBuyer(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return List.of(
                    debit(new AccountRef.Member(input.buyerId()), input.amount()),
                    credit(system(DEPOSIT_RESERVATION), input.amount()));
        }
    },

    /** 예치금 결제완료: 예치금 결제 예약금(2110) 차변 / 주문결제보관금(2100) 대변 */
    DEPOSIT_PAYMENT_COMPLETED(false) {
        @Override
        public List<Posting> postings(PostingInput input) {
            return List.of(
                    debit(system(DEPOSIT_RESERVATION), input.amount()),
                    credit(system(ORDER_PAYMENT_HOLDING), input.amount()));
        }
    },

    /** 예치금 예약 해제 (결제 전 취소): 예치금 결제 예약금(2110) 차변 / 회원 예치금(구매자) 대변 */
    DEPOSIT_RESERVATION_RELEASED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireBuyer(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return List.of(
                    debit(system(DEPOSIT_RESERVATION), input.amount()),
                    credit(new AccountRef.Member(input.buyerId()), input.amount()));
        }
    },

    /** 예치금 결제 취소 (결제 후 취소): 주문결제보관금(2100) 차변 / 회원 예치금(구매자) 대변 */
    DEPOSIT_PAYMENT_CANCELLED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireBuyer(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return List.of(
                    debit(system(ORDER_PAYMENT_HOLDING), input.amount()),
                    credit(new AccountRef.Member(input.buyerId()), input.amount()));
        }
    },

    /** 결산 정리 분개: 종류({@link AdjustmentType})가 정한 차변 계정 / 대변 계정, 같은 금액 */
    ADJUSTING_ENTRY(true) {
        @Override
        public String validate(PostingInput input) {
            return input.adjustmentType() == null ? "adjustmentType 이 필요합니다." : null;
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            AdjustmentType type = input.adjustmentType();
            return List.of(
                    debit(system(type.debit()), input.amount()),
                    credit(system(type.credit()), input.amount()));
        }
    };

    private final boolean manual;

    LedgerEventType(boolean manual) {
        this.manual = manual;
    }

    /** 이 이벤트에 맞지 않는 입력이면 사유, 맞으면 null. 금액은 공통으로 0보다 커야 한다. */
    public String validate(PostingInput input) {
        return null;
    }

    /** 분개 규칙. {@link #validate(PostingInput)} 를 통과한 입력에만 부른다. */
    public abstract List<Posting> postings(PostingInput input);

    /** API 로 직접 기록할 수 있는 이벤트 (예치금 충전, 결산 정리 분개) */
    public boolean isManual() {
        return manual;
    }

    /** 이름으로 찾는다. 없으면 {@link InvalidInputException}. */
    public static LedgerEventType from(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidInputException("eventType 은 필수입니다.");
        }
        return Arrays.stream(values()).filter(t -> t.name().equals(name)).findFirst()
                .orElseThrow(() -> new InvalidInputException("지원하지 않는 eventType 입니다. (" + name + ")"));
    }

    /** API 로 직접 기록할 수 있는 이벤트 이름들 (오류 메시지용) */
    public static String manualNames() {
        return Arrays.stream(values()).filter(LedgerEventType::isManual).map(Enum::name)
                .collect(Collectors.joining(", "));
    }

    private static AccountRef system(SystemAccount account) {
        return new AccountRef.System(account);
    }

    private static List<Posting> paymentCompleted(SystemAccount receivable, long amount) {
        return List.of(debit(system(receivable), amount), credit(system(ORDER_PAYMENT_HOLDING), amount));
    }

    private static List<Posting> paymentReversed(SystemAccount receivable, long amount) {
        return List.of(debit(system(ORDER_PAYMENT_HOLDING), amount), credit(system(receivable), amount));
    }

    private static String requireBuyer(PostingInput input) {
        return input.buyerId() == null ? "buyerId 가 필요합니다." : null;
    }
}
