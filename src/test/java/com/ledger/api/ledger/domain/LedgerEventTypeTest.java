package com.ledger.api.ledger.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 분개 규칙: 모든 이벤트의 차변 합 = 대변 합, 이벤트별 입력 검사, 계정. */
class LedgerEventTypeTest {

    /** 마감 분개 차변 합 = 수수료 수익 잔액 10,000 = amount */
    private static final List<ClosingLine> CLOSING = List.of(new ClosingLine(SystemAccount.FEE_REVENUE, 10_000));
    private static final PostingInput FULL =
            new PostingInput(10_000L, 1_000L, 2L, 1L, 3L, AdjustmentType.ACCRUED_EXPENSE, CLOSING);

    @ParameterizedTest
    @EnumSource(value = LedgerEventType.class, mode = EnumSource.Mode.EXCLUDE, names = "REVERSAL")
    @DisplayName("모든 이벤트는 필요한 값이 있으면 차변 합과 대변 합이 같다 (역분개는 원 거래로 만든다)")
    void balanced(LedgerEventType type) {
        List<Posting> postings = LedgerTransaction.postingsOf(type, FULL);

        long debit = postings.stream().filter(p -> p.direction() == Direction.DEBIT).mapToLong(Posting::amount).sum();
        long credit = postings.stream().filter(p -> p.direction() == Direction.CREDIT).mapToLong(Posting::amount).sum();
        assertThat(debit).isEqualTo(credit).isPositive();
    }

    @ParameterizedTest
    @EnumSource(value = LedgerEventType.class, mode = EnumSource.Mode.EXCLUDE, names = "REVERSAL")
    @DisplayName("모든 이벤트는 시스템 계정을 하나 이상 쓴다 (역분개는 원 거래와 같은 계정을 쓴다) (기간 마감이 시스템 계정 잔액 잠금으로 기록을 막는 전제)")
    void touchesSystemAccount(LedgerEventType type) {
        for (AdjustmentType adjustment : AdjustmentType.values()) {
            PostingInput input = new PostingInput(10_000L, 1_000L, 2L, 1L, 3L, adjustment, CLOSING);
            assertThat(LedgerTransaction.postingsOf(type, input))
                    .anyMatch(p -> p.account() instanceof AccountRef.System);
        }
    }

    @Test
    @DisplayName("API 로 직접 기록할 수 있는 이벤트는 예치금 충전, 결산 정리 분개, PG 정산 입금뿐이다")
    void manual() {
        assertThat(List.of(LedgerEventType.values()).stream().filter(LedgerEventType::isManual))
                .containsExactly(LedgerEventType.DEPOSIT_CHARGED, LedgerEventType.ADJUSTING_ENTRY);
    }

    @Test
    @DisplayName("정산 회수: 결제수단 채권 차변 금액 / 보통예금 대변 금액 - 수수료, 지급수수료 대변 수수료")
    void settlementCancelled() {
        assertThat(LedgerTransaction.postingsOf(LedgerEventType.CREDIT_CARD_SETTLEMENT_CANCELLED,
                PostingInput.of(30_000).withFee(660))).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.CARD_RECEIVABLE), Direction.DEBIT, 30_000),
                new Posting(new AccountRef.System(SystemAccount.ORDINARY_DEPOSIT), Direction.CREDIT, 29_340),
                new Posting(new AccountRef.System(SystemAccount.COMMISSION_EXPENSE), Direction.CREDIT, 660));
        assertThat(LedgerTransaction.postingsOf(LedgerEventType.MOBILE_SETTLEMENT_CANCELLED,
                PostingInput.of(20).withFee(0))).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.MOBILE_RECEIVABLE), Direction.DEBIT, 20),
                new Posting(new AccountRef.System(SystemAccount.ORDINARY_DEPOSIT), Direction.CREDIT, 20));
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.MOBILE_SETTLEMENT_CANCELLED,
                PostingInput.of(1_000))).isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("fee");
    }

    @Test
    @DisplayName("정산 입금: 보통예금 차변 금액 - 수수료, 지급수수료 차변 수수료 / 결제수단 채권 대변 금액")
    void settlementReceived() {
        assertThat(LedgerTransaction.postingsOf(LedgerEventType.CREDIT_CARD_SETTLEMENT_RECEIVED,
                PostingInput.of(30_000).withFee(600))).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.ORDINARY_DEPOSIT), Direction.DEBIT, 29_400),
                new Posting(new AccountRef.System(SystemAccount.COMMISSION_EXPENSE), Direction.DEBIT, 600),
                new Posting(new AccountRef.System(SystemAccount.CARD_RECEIVABLE), Direction.CREDIT, 30_000));
        assertThat(LedgerTransaction.postingsOf(LedgerEventType.MOBILE_SETTLEMENT_RECEIVED,
                PostingInput.of(5_000).withFee(0))).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.ORDINARY_DEPOSIT), Direction.DEBIT, 5_000),
                new Posting(new AccountRef.System(SystemAccount.MOBILE_RECEIVABLE), Direction.CREDIT, 5_000));
        assertThat(LedgerEventType.BANK_TRANSFER_SETTLEMENT_RECEIVED.postings(PostingInput.of(1_000).withFee(10)))
                .last().extracting(p -> ((AccountRef.System) p.account()).account())
                .isEqualTo(SystemAccount.BANK_TRANSFER_RECEIVABLE);

        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CREDIT_CARD_SETTLEMENT_RECEIVED,
                PostingInput.of(1_000))).isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("fee");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CREDIT_CARD_SETTLEMENT_RECEIVED,
                PostingInput.of(1_000).withFee(1_000))).isInstanceOf(InvalidLedgerRequestException.class);
    }

    @Test
    @DisplayName("구매확정: 보관금 차변 / 판매자 예치금(금액 - 수수료), 수수료 수익 대변")
    void purchaseConfirmed() {
        List<Posting> postings = LedgerEventType.PURCHASE_CONFIRMED.postings(PostingInput.of(10_000).withSale(2L, 1_000));

        assertThat(postings).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.ORDER_PAYMENT_HOLDING), Direction.DEBIT, 10_000),
                new Posting(new AccountRef.Member(2L), Direction.CREDIT, 9_000),
                new Posting(new AccountRef.System(SystemAccount.FEE_REVENUE), Direction.CREDIT, 1_000));
    }

    @Test
    @DisplayName("구매확정 수수료가 0원이면 수수료 수익 줄은 없다")
    void purchaseConfirmedWithoutFee() {
        assertThat(LedgerEventType.PURCHASE_CONFIRMED.postings(PostingInput.of(5).withSale(2L, 0))).hasSize(2);
    }

    @Test
    @DisplayName("예치금 예약: 구매자 예치금 차변 / 예치금 결제 예약금 대변")
    void depositReserved() {
        assertThat(LedgerEventType.DEPOSIT_RESERVED.postings(PostingInput.of(3_000).withBuyer(1L))).containsExactly(
                new Posting(new AccountRef.Member(1L), Direction.DEBIT, 3_000),
                new Posting(new AccountRef.System(SystemAccount.DEPOSIT_RESERVATION), Direction.CREDIT, 3_000));
    }

    @Test
    @DisplayName("결산 정리 분개는 종류가 정한 계정을 쓴다")
    void adjusting() {
        assertThat(LedgerEventType.ADJUSTING_ENTRY.postings(PostingInput.of(500).withAdjustment(AdjustmentType.BAD_DEBT_ALLOWANCE)))
                .extracting(p -> ((AccountRef.System) p.account()).account().code())
                .containsExactly("5200", "1119");
    }

    @Test
    @DisplayName("마감 분개: 수익 차변·비용 대변으로 0 을 만들고 순이익은 이익잉여금 대변")
    void closingNetIncome() {
        PostingInput input = PostingInput.closing(List.of(
                new ClosingLine(SystemAccount.FEE_REVENUE, 3_000),
                new ClosingLine(SystemAccount.COMMISSION_EXPENSE, 1_000),
                new ClosingLine(SystemAccount.BAD_DEBT_EXPENSE, 0)));

        assertThat(input.amount()).isEqualTo(3_000);
        assertThat(LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY, input)).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.FEE_REVENUE), Direction.DEBIT, 3_000),
                new Posting(new AccountRef.System(SystemAccount.COMMISSION_EXPENSE), Direction.CREDIT, 1_000),
                new Posting(new AccountRef.System(SystemAccount.RETAINED_EARNINGS), Direction.CREDIT, 2_000));
    }

    @Test
    @DisplayName("마감 분개: 순손실이면 이익잉여금 차변, 음수 잔액은 같은 쪽에 기록해 0 을 만든다")
    void closingNetLoss() {
        PostingInput input = PostingInput.closing(List.of(
                new ClosingLine(SystemAccount.FEE_REVENUE, -500),
                new ClosingLine(SystemAccount.COMMISSION_EXPENSE, 1_200)));

        assertThat(LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY, input)).containsExactly(
                new Posting(new AccountRef.System(SystemAccount.FEE_REVENUE), Direction.CREDIT, 500),
                new Posting(new AccountRef.System(SystemAccount.COMMISSION_EXPENSE), Direction.CREDIT, 1_200),
                new Posting(new AccountRef.System(SystemAccount.RETAINED_EARNINGS), Direction.DEBIT, 1_700));
    }

    @Test
    @DisplayName("마감 분개: 수익과 비용이 같으면 이익잉여금 줄은 없다")
    void closingBreakEven() {
        PostingInput input = PostingInput.closing(List.of(
                new ClosingLine(SystemAccount.FEE_REVENUE, 800),
                new ClosingLine(SystemAccount.COMMISSION_EXPENSE, 800)));

        assertThat(LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY, input))
                .noneMatch(p -> ((AccountRef.System) p.account()).account() == SystemAccount.RETAINED_EARNINGS);
    }

    @Test
    @DisplayName("마감 분개는 손익 계정만, 한 번씩, 차변 합과 같은 금액으로만 받는다")
    void closingInvalid() {
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY,
                PostingInput.closing(List.of(new ClosingLine(SystemAccount.ORDINARY_DEPOSIT, 100)))))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("1100");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY,
                PostingInput.closing(List.of(new ClosingLine(SystemAccount.FEE_REVENUE, 100),
                        new ClosingLine(SystemAccount.FEE_REVENUE, 50)))))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("두 번");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY,
                new PostingInput(999, null, null, null, null, null, CLOSING)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("차변 합");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CLOSING_ENTRY, PostingInput.of(1)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("closingLines");
    }

    @Test
    @DisplayName("역분개: 같은 계정·금액에 차변·대변을 바꾸고, eventId 는 원 거래 id, referenceId 는 원 거래와 같다")
    void reversal() {
        Instant now = Instant.parse("2026-12-01T00:00:00Z");
        LedgerTransaction original = LedgerTransaction.reconstitute(7L, LedgerEventType.DEPOSIT_CHARGED, "e-1", "member:3",
                now, now, null, null, List.of(
                        LedgerEntry.reconstitute(1L, 7L, 1L, Direction.DEBIT, 5_000, now),
                        LedgerEntry.reconstitute(2L, 7L, 20L, Direction.CREDIT, 5_000, now)));

        LedgerTransaction reversal = original.reversal(now.plusSeconds(60), "취소", now);

        assertThat(reversal.getEventType()).isEqualTo(LedgerEventType.REVERSAL);
        assertThat(reversal.getEventId()).isEqualTo("7");
        assertThat(reversal.getReferenceId()).isEqualTo("member:3");
        assertThat(reversal.getReversalOf()).isEqualTo(7L);
        assertThat(reversal.getEffectiveAt()).isEqualTo(now.plusSeconds(60));
        assertThat(reversal.balanceDeltas()).containsExactly(
                new LedgerTransaction.BalanceDelta(1L, 0, 5_000),
                new LedgerTransaction.BalanceDelta(20L, 5_000, 0));

        LedgerTransaction saved = LedgerTransaction.reconstitute(8L, LedgerEventType.REVERSAL, "7", "member:3",
                now, now, null, 7L, reversal.getEntries());
        assertThatThrownBy(() -> saved.reversal(now, null, now))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("다시 역분개");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.REVERSAL, FULL))
                .isInstanceOf(InvalidLedgerRequestException.class);
    }

    @Test
    @DisplayName("이벤트에 필요한 값이 없으면 InvalidLedgerRequestException")
    void missingValues() {
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.DEPOSIT_CHARGED, PostingInput.of(1)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("memberId");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.DEPOSIT_RESERVED, PostingInput.of(1)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("buyerId");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.ADJUSTING_ENTRY, PostingInput.of(1)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("adjustmentType");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.PURCHASE_CONFIRMED,
                PostingInput.of(100).withSale(2L, 100)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("fee");
        assertThatThrownBy(() -> LedgerTransaction.postingsOf(LedgerEventType.CREDIT_CARD_PAYMENT_COMPLETED, PostingInput.of(0)))
                .isInstanceOf(InvalidLedgerRequestException.class).hasMessageContaining("amount");
    }

    @Test
    @DisplayName("없는 이벤트 이름이나 결산 정리 분개 종류는 400 계열 예외")
    void unknownNames() {
        assertThatThrownBy(() -> LedgerEventType.from("REFUND")).hasMessageContaining("지원하지 않는 eventType");
        assertThatThrownBy(() -> AdjustmentType.from("NOPE")).hasMessageContaining("ACCRUED_REVENUE");
    }

    @Test
    @DisplayName("거래의 전기 금액은 계정별로 합쳐 account id 오름차순으로 나온다")
    void balanceDeltas() {
        AtomicLong ids = new AtomicLong(10);
        // 시스템 계정은 큰 id, 회원 계정은 작은 id 를 주어 순서가 분개 순서와 다르게 한다
        LedgerTransaction tx = LedgerTransaction.record(LedgerEventType.PURCHASE_CONFIRMED, "e", "r", Instant.EPOCH, null,
                PostingInput.of(10_000).withSale(2L, 1_000),
                ref -> ref instanceof AccountRef.Member ? 1L : ids.incrementAndGet(), Instant.EPOCH);

        assertThat(tx.balanceDeltas()).containsExactly(
                new LedgerTransaction.BalanceDelta(1L, 0, 9_000),
                new LedgerTransaction.BalanceDelta(11L, 10_000, 0),
                new LedgerTransaction.BalanceDelta(12L, 0, 1_000));
    }
}
