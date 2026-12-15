package com.ledger.api.ledger.domain;

import com.ledger.api.common.exception.InvalidInputException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.ledger.api.ledger.domain.Posting.credit;
import static com.ledger.api.ledger.domain.Posting.debit;
import static com.ledger.api.ledger.domain.SystemAccount.BANK_TRANSFER_RECEIVABLE;
import static com.ledger.api.ledger.domain.SystemAccount.CARD_RECEIVABLE;
import static com.ledger.api.ledger.domain.SystemAccount.COMMISSION_EXPENSE;
import static com.ledger.api.ledger.domain.SystemAccount.DEPOSIT_RESERVATION;
import static com.ledger.api.ledger.domain.SystemAccount.FEE_REVENUE;
import static com.ledger.api.ledger.domain.SystemAccount.MOBILE_RECEIVABLE;
import static com.ledger.api.ledger.domain.SystemAccount.ORDER_PAYMENT_HOLDING;
import static com.ledger.api.ledger.domain.SystemAccount.ORDINARY_DEPOSIT;
import static com.ledger.api.ledger.domain.SystemAccount.RETAINED_EARNINGS;

/**
 * 원장에 기록하는 업무 이벤트와 분개 규칙. 계정과 차변·대변은 원장이 정한다 (부르는 쪽은 값만 넘긴다).
 * 모든 규칙은 차변 합 = 대변 합이다.
 *
 * <p>{@link #isManual()} 인 이벤트만 API 로 직접 기록할 수 있다. 나머지는 주문 유스케이스가 주문과 같은 트랜잭션에서 기록한다.
 * PG 정산 입금도 결제완료 직후 주문 유스케이스가 함께 기록한다 (카드·휴대폰 결제 취소면 정산 회수도 함께).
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
    },

    /**
     * 카드 정산 입금: 결제완료 직후 PG 가 카드 결제 대금에서 수수료를 떼고 보낸 돈이 들어왔다.
     * 보통예금(1100) 차변 amount - fee, 지급수수료(5100) 차변 fee (0원이면 생략) / 카드 매출채권(1111) 대변 amount
     */
    CREDIT_CARD_SETTLEMENT_RECEIVED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireSettlementFee(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return settlementReceived(CARD_RECEIVABLE, input);
        }
    },

    /** 계좌이체 정산 입금: 보통예금(1100) amount - fee, 지급수수료(5100) fee / 계좌이체 미수금(1120) amount */
    BANK_TRANSFER_SETTLEMENT_RECEIVED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireSettlementFee(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return settlementReceived(BANK_TRANSFER_RECEIVABLE, input);
        }
    },

    /** 휴대폰 결제 정산 입금: 보통예금(1100) amount - fee, 지급수수료(5100) fee / 휴대폰 결제 미수금(1130) amount */
    MOBILE_SETTLEMENT_RECEIVED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireSettlementFee(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return settlementReceived(MOBILE_RECEIVABLE, input);
        }
    },

    /**
     * 카드 정산 회수 (정산 입금 후 결제 취소): PG 가 입금했던 돈과 수수료를 돌려받는다. 카드 정산 입금의 반대.
     * 카드 매출채권(1111) 차변 amount / 보통예금(1100) 대변 amount - fee, 지급수수료(5100) 대변 fee (0원이면 생략)
     */
    CREDIT_CARD_SETTLEMENT_CANCELLED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireSettlementFee(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return settlementCancelled(CARD_RECEIVABLE, input);
        }
    },

    /** 휴대폰 결제 정산 회수: 휴대폰 결제 미수금(1130) amount / 보통예금(1100) amount - fee, 지급수수료(5100) fee */
    MOBILE_SETTLEMENT_CANCELLED(false) {
        @Override
        public String validate(PostingInput input) {
            return requireSettlementFee(input);
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return settlementCancelled(MOBILE_RECEIVABLE, input);
        }
    },

    /**
     * 마감 분개: 기간 마감 때 원장이 직접 기록한다. 손익 계정(수익·비용) 잔액을 0 으로 만들고 그 차액(당기순이익)을
     * 이익잉여금(3100)으로 넘긴다. 수익은 차변, 비용은 대변으로 잔액만큼 (잔액이 음수면 반대로),
     * 순이익이면 3100 대변, 순손실이면 3100 차변.
     */
    CLOSING_ENTRY(false) {
        @Override
        public String validate(PostingInput input) {
            List<ClosingLine> lines = input.closingLines();
            if (lines == null || lines.isEmpty()) {
                return "closingLines 가 필요합니다.";
            }
            Set<SystemAccount> seen = new HashSet<>();
            for (ClosingLine line : lines) {
                if (!ClosingLine.isIncomeStatementAccount(line.account().type())) {
                    return "마감 분개는 수익·비용 계정만 마감합니다: " + line.account().code();
                }
                if (!seen.add(line.account())) {
                    return "같은 계정이 두 번 있습니다: " + line.account().code();
                }
            }
            long debit = closingPostings(lines).stream()
                    .filter(p -> p.direction() == Direction.DEBIT).mapToLong(Posting::amount).sum();
            return debit == input.amount() ? null : "amount 는 마감 분개의 차변 합(" + debit + ")이어야 합니다.";
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            return closingPostings(input.closingLines());
        }
    },

    /**
     * 역분개: 기록된 거래의 분개를 차변·대변만 바꿔 같은 금액으로 다시 기록해 그 거래를 없앤다.
     * 분개 규칙이 아니라 원 거래로 만든다 ({@link LedgerTransaction#reversalOf}). eventId 는 원 거래 id 라
     * 한 거래는 한 번만 역분개된다. 기간 집계에서는 원 거래와 같은 종류(결산 정리·마감 분개)로 센다.
     */
    REVERSAL(false) {
        @Override
        public String validate(PostingInput input) {
            return "역분개는 원 거래로만 만듭니다.";
        }

        @Override
        public List<Posting> postings(PostingInput input) {
            throw new UnsupportedOperationException("역분개는 원 거래로만 만듭니다.");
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

    /** 손익 계정 잔액을 0 으로 만들고 순이익을 이익잉여금으로 넘기는 분개. 잔액이 모두 0 이면 빈 목록. */
    static List<Posting> closingPostings(List<ClosingLine> lines) {
        List<Posting> postings = new ArrayList<>();
        long netIncome = 0;
        for (ClosingLine line : lines) {
            long balance = line.balance();
            if (balance == 0) {
                continue;
            }
            // 정상 잔액 방향의 반대쪽에 잔액만큼 기록하면 0 이 된다 (음수 잔액이면 같은 쪽).
            Direction normal = line.account().normalBalance();
            Direction side = balance > 0 ? normal.opposite() : normal;
            postings.add(new Posting(system(line.account()), side, Math.abs(balance)));
            netIncome = line.account().type() == AccountType.REVENUE
                    ? Math.addExact(netIncome, balance)
                    : Math.subtractExact(netIncome, balance);
        }
        if (netIncome > 0) {
            postings.add(credit(system(RETAINED_EARNINGS), netIncome));
        } else if (netIncome < 0) {
            postings.add(debit(system(RETAINED_EARNINGS), -netIncome));
        }
        return postings;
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

    /** 정산 입금: 받을 돈(채권) 전액이 줄고, 수수료를 뺀 만큼 보통예금이, 수수료만큼 지급수수료가 는다 */
    private static List<Posting> settlementReceived(SystemAccount receivable, PostingInput input) {
        long fee = input.fee();
        Posting cash = debit(system(ORDINARY_DEPOSIT), input.amount() - fee);
        Posting settled = credit(system(receivable), input.amount());
        return fee > 0
                ? List.of(cash, debit(system(COMMISSION_EXPENSE), fee), settled)
                : List.of(cash, settled);
    }

    /** 정산 회수: 정산 입금의 반대. 채권이 다시 늘고, 보통예금과 지급수수료가 입금 때만큼 준다 */
    private static List<Posting> settlementCancelled(SystemAccount receivable, PostingInput input) {
        long fee = input.fee();
        Posting restored = debit(system(receivable), input.amount());
        Posting cash = credit(system(ORDINARY_DEPOSIT), input.amount() - fee);
        return fee > 0
                ? List.of(restored, cash, credit(system(COMMISSION_EXPENSE), fee))
                : List.of(restored, cash);
    }

    private static String requireSettlementFee(PostingInput input) {
        if (input.fee() == null) {
            return "fee(PG 수수료) 가 필요합니다. 없으면 0 을 보내세요.";
        }
        if (input.fee() < 0 || input.fee() >= input.amount()) {
            return "fee 는 0 이상, amount 보다 작아야 합니다.";
        }
        return null;
    }

    private static String requireBuyer(PostingInput input) {
        return input.buyerId() == null ? "buyerId 가 필요합니다." : null;
    }
}
