package com.ledger.api.order.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Order 도메인 모델.
 *
 * <p>프레임워크/영속성 기술에 대한 의존이 없다. 영속성 매핑은 어댑터 쪽의 {@code OrderJpaEntity} 가 맡는다.
 *
 * <p>금액 관계: 저장 금액(totalAmount) = 예치금(depositAmount) + 결제 금액(paymentAmount) = amount + fee.
 * 수수료는 {@link FeePolicy} 를 따른다. 예치금 잔액 확인과 원장 기록은 주문 유스케이스가 원장(ledger)과 함께 한다.
 */
public class Order {

    private final Long no;
    private final long buyerId;
    private final long sellerId;
    private final PayMethod payMethod;
    private final long amount;
    private final long fee;
    private final long depositAmount;
    private OrderStatus status;
    /** 낙관적 락 버전. 새 주문은 null 이고 영속성 어댑터가 채운다. */
    private final Long version;
    private final Instant createdAt;
    private Instant updatedAt;

    private Order(Long no, long buyerId, long sellerId, PayMethod payMethod, long amount, long fee,
                  long depositAmount, OrderStatus status, Long version, Instant createdAt, Instant updatedAt) {
        this.no = no;
        this.buyerId = buyerId;
        this.sellerId = sellerId;
        this.payMethod = Objects.requireNonNull(payMethod, "payMethod는 필수입니다.");
        this.amount = amount;
        this.fee = fee;
        this.depositAmount = depositAmount;
        this.status = Objects.requireNonNull(status, "status는 필수입니다.");
        this.version = version;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt은 필수입니다.");
    }

    /**
     * 새 주문. 주문 번호는 영속성 어댑터가 채운다.
     *
     * @param paymentAmount 결제수단으로 낼 금액
     * @param depositAmount 회원 예치금으로 낼 금액
     */
    public static Order create(long buyerId, long sellerId, PayMethod payMethod,
                               long paymentAmount, long depositAmount, Instant now) {
        if (buyerId == sellerId) {
            throw new SelfOrderNotAllowedException();
        }
        validateAmounts(paymentAmount, depositAmount);
        FeePolicy.FeeBreakdown breakdown = FeePolicy.calculate(Math.addExact(paymentAmount, depositAmount));
        return new Order(null, buyerId, sellerId, payMethod, breakdown.amount(), breakdown.fee(),
                depositAmount, OrderStatus.CREATED, null, now, now);
    }

    /** 저장소에서 읽어온 상태를 도메인 모델로 되살린다. 어댑터에서만 사용한다. */
    public static Order reconstitute(Long no, long buyerId, long sellerId, PayMethod payMethod, long amount, long fee,
                                     long depositAmount, OrderStatus status, Long version,
                                     Instant createdAt, Instant updatedAt) {
        Objects.requireNonNull(no, "no는 필수입니다.");
        Objects.requireNonNull(version, "version은 필수입니다.");
        return new Order(no, buyerId, sellerId, payMethod, amount, fee, depositAmount, status, version,
                createdAt, updatedAt);
    }

    private static void validateAmounts(long paymentAmount, long depositAmount) {
        if (paymentAmount < 0 || depositAmount < 0 || paymentAmount + depositAmount <= 0) {
            throw new InvalidOrderAmountException(paymentAmount, depositAmount);
        }
    }

    /** 요청한 회원이 이 주문의 구매자인지 판매자인지. 둘 다 아니면 비어 있다. */
    public Optional<OrderActor> actorOf(long memberId) {
        if (memberId == buyerId) {
            return Optional.of(OrderActor.BUYER);
        }
        if (memberId == sellerId) {
            return Optional.of(OrderActor.SELLER);
        }
        return Optional.empty();
    }

    /**
     * 요청한 회원의 입장에서 상태를 바꾸고 이전 상태를 돌려준다. 전이·주체 규칙은 {@link OrderStatus} 를 따른다.
     *
     * @throws OrderAccessDeniedException             주문 당사자가 아니거나, 그 전이를 할 수 없는 입장인 경우
     * @throws InvalidOrderStatusTransitionException 현재 상태에서 갈 수 없는 상태인 경우
     */
    public OrderStatus changeStatus(OrderStatus to, long memberId, Instant now) {
        Objects.requireNonNull(to, "to는 필수입니다.");
        OrderActor actor = actorOf(memberId).orElseThrow(OrderAccessDeniedException::new);
        OrderStatus from = status;
        OrderActor allowed = from.actorFor(to)
                .orElseThrow(() -> new InvalidOrderStatusTransitionException(from, to));
        if (allowed != actor) {
            throw new OrderAccessDeniedException(actor.name() + " 는 주문을 " + to.name() + " 상태로 바꿀 수 없습니다.");
        }
        this.status = to;
        this.updatedAt = now;
        return from;
    }

    public boolean isNew() {
        return no == null;
    }

    /** 저장 금액 = 예치금 + 결제 금액 = amount + fee */
    public long getTotalAmount() {
        return amount + fee;
    }

    /** 결제 금액: 결제수단으로 내는 금액 = 저장 금액 - 예치금 */
    public long getPaymentAmount() {
        return getTotalAmount() - depositAmount;
    }

    public Long getNo() {
        return no;
    }

    public long getBuyerId() {
        return buyerId;
    }

    public long getSellerId() {
        return sellerId;
    }

    public PayMethod getPayMethod() {
        return payMethod;
    }

    /** 수수료를 뺀 금액 */
    public long getAmount() {
        return amount;
    }

    public long getFee() {
        return fee;
    }

    public long getDepositAmount() {
        return depositAmount;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
