package com.ledger.api.usecase.order.ledger;

import com.ledger.api.ledger.application.LedgerPostCommand;
import com.ledger.api.ledger.domain.LedgerEventType;
import com.ledger.api.ledger.domain.PostingInput;
import com.ledger.api.order.application.OrderStatusChange;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderHistory;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.order.domain.PayMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 주문 이벤트 → 원장 기록 요청. 주문 유스케이스가 주문과 같은 트랜잭션에서 기록한다.
 *
 * <ul>
 *   <li>주문 생성 (예치금 사용): DEPOSIT_RESERVED (회원 예치금 → 예치금 결제 예약금). event_id = order:{주문 번호}</li>
 *   <li>결제완료(PAID): 결제수단별 결제완료(결제 금액) + DEPOSIT_PAYMENT_COMPLETED(예치금). 0원이면 생략</li>
 *   <li>결제 후 취소(PAID·PREPARING → CANCELLED): 결제수단별 취소(결제 금액) + DEPOSIT_PAYMENT_CANCELLED(예치금).
 *       카드·휴대폰은 역분개, 계좌이체와 예치금은 구매자 회원 예치금으로 돌려준다</li>
 *   <li>결제 전 취소(CREATED → CANCELLED): 예치금을 썼으면 DEPOSIT_RESERVATION_RELEASED</li>
 *   <li>구매확정(CONFIRMED): PURCHASE_CONFIRMED (주문결제보관금 → 판매자 회원 예치금 + 판매수수료 수익)</li>
 * </ul>
 * 상태 변경으로 생긴 기록의 event_id 는 order_history:{이력 id} 다. 같은 이력의 기록들은 event_type 이 달라 각각 한 번씩만 기록된다.
 */
public final class OrderLedgerPostings {

    /** 결제를 받은 뒤, 배송 전 상태. 여기서 취소하면 결제를 되돌린다. */
    static final Set<OrderStatus> PAID_BEFORE_SHIPPING = Set.of(OrderStatus.PAID, OrderStatus.PREPARING);

    private static final Map<PayMethod, LedgerEventType> COMPLETED = Map.of(
            PayMethod.CARD, LedgerEventType.CREDIT_CARD_PAYMENT_COMPLETED,
            PayMethod.BANK_TRANSFER, LedgerEventType.BANK_TRANSFER_PAYMENT_COMPLETED,
            PayMethod.MOBILE, LedgerEventType.MOBILE_PAYMENT_COMPLETED);

    private static final Map<PayMethod, LedgerEventType> CANCELLED = Map.of(
            PayMethod.CARD, LedgerEventType.CREDIT_CARD_PAYMENT_CANCELLED,
            PayMethod.BANK_TRANSFER, LedgerEventType.BANK_TRANSFER_PAYMENT_CANCELLED,
            PayMethod.MOBILE, LedgerEventType.MOBILE_PAYMENT_CANCELLED);

    private OrderLedgerPostings() {
    }

    /** 예치금을 쓴 주문이면 예치금 예약 */
    public static Optional<LedgerPostCommand> forCreation(Order order) {
        if (order.getDepositAmount() <= 0) {
            return Optional.empty();
        }
        String key = "order:" + order.getNo();
        return Optional.of(new LedgerPostCommand(LedgerEventType.DEPOSIT_RESERVED, key, key, order.getCreatedAt(),
                PostingInput.of(order.getDepositAmount()).withBuyer(order.getBuyerId()), null));
    }

    public static List<LedgerPostCommand> forStatusChange(OrderStatusChange change) {
        Order order = change.order();
        long payment = order.getPaymentAmount();
        long deposit = order.getDepositAmount();
        List<Request> requests = new ArrayList<>();
        switch (order.getStatus()) {
            case PAID -> {
                requests.add(new Request(COMPLETED.get(order.getPayMethod()), payment, false));
                requests.add(new Request(LedgerEventType.DEPOSIT_PAYMENT_COMPLETED, deposit, false));
            }
            case CANCELLED -> {
                if (PAID_BEFORE_SHIPPING.contains(change.from())) {
                    requests.add(new Request(CANCELLED.get(order.getPayMethod()), payment, true));
                    requests.add(new Request(LedgerEventType.DEPOSIT_PAYMENT_CANCELLED, deposit, true));
                } else {
                    requests.add(new Request(LedgerEventType.DEPOSIT_RESERVATION_RELEASED, deposit, true));
                }
            }
            case CONFIRMED -> {
                return List.of(command(LedgerEventType.PURCHASE_CONFIRMED, change.history(), order,
                        PostingInput.of(order.getTotalAmount()).withSale(order.getSellerId(), order.getFee())));
            }
            default -> {
                return List.of();
            }
        }
        return requests.stream()
                .filter(r -> r.amount() > 0)
                .map(r -> {
                    PostingInput input = PostingInput.of(r.amount());
                    return command(r.eventType(), change.history(), order,
                            r.withBuyer() ? input.withBuyer(order.getBuyerId()) : input);
                })
                .toList();
    }

    private static LedgerPostCommand command(LedgerEventType eventType, OrderHistory history, Order order,
                                             PostingInput input) {
        return new LedgerPostCommand(eventType, "order_history:" + history.getId(), "order:" + order.getNo(),
                history.getCreatedAt(), input, null);
    }

    private record Request(LedgerEventType eventType, long amount, boolean withBuyer) {
    }
}
