package com.ledger.api.usecase.demo.scenario;

import com.ledger.api.common.time.OverridableClock;
import com.ledger.api.usecase.ledger.PostLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.ReverseLedgerTransactionUseCase;
import com.ledger.api.usecase.ledger.dto.PostLedgerTransactionAppRequest;
import com.ledger.api.usecase.ledger.dto.ReverseLedgerTransactionAppRequest;
import com.ledger.api.usecase.member.JoinMemberUseCase;
import com.ledger.api.usecase.member.dto.JoinMemberAppRequest;
import com.ledger.api.usecase.order.ChangeOrderStatusUseCase;
import com.ledger.api.usecase.order.CreateOrderUseCase;
import com.ledger.api.usecase.order.dto.ChangeOrderStatusAppRequest;
import com.ledger.api.usecase.order.dto.CreateOrderAppRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

/**
 * 데모 데이터 시나리오: 지난달 1일 00:00(한국 시간)부터 {@code now} 까지의 거래를 만든다.
 *
 * <p>API 와 같은 유스케이스를 거치므로 주문 규칙, 주문 이력, 원장 분개가 실제 동작과 같다.
 * 각 사건은 {@link OverridableClock#at} 으로 그 사건의 시각에 실행해, 주문 시각과 원장 effective_at 이 과거 날짜로 남는다.
 * 사건마다 유스케이스가 각자 트랜잭션을 연다. 지금보다 뒤의 사건(아직 오지 않은 배송·정산 등)은 만들지 않는다.
 *
 * <p>만드는 것
 * <ul>
 *   <li>회원: 구매자 6명, 판매자 4명</li>
 *   <li>예치금 충전 (구매자), 중복 충전과 그 역분개 1건</li>
 *   <li>주문 (하루 1~3건): 카드·계좌이체·휴대폰, 예치금 미사용·일부·전액, 결제 전 취소, 결제 후 취소,
 *       상품 준비 중 취소, 배송, 구매확정, 반품, 결제하지 않은 주문</li>
 *   <li>PG 정산 입금: 결제수단별로 결제일 +2일 10:00 에 그날 결제분(정산 전 취소분 차감)을 수수료를 떼고 입금</li>
 *   <li>지난달 말 결산 정리 분개: 아직 정산되지 않은 지난달 결제분의 PG 수수료를 미지급비용으로 계상 (autoReverse)</li>
 * </ul>
 * 기간 마감은 하지 않는다. 지난달은 바로 마감해 볼 수 있고, 이번 달은 계속 기록할 수 있다.
 */
public class DemoDataScenario {

    private static final Logger log = LoggerFactory.getLogger(DemoDataScenario.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final List<String> METHODS = List.of("CARD", "BANK_TRANSFER", "MOBILE");
    /** 결제수단별 PG 수수료율 (천분율) */
    private static final Map<String, Long> PG_FEE_PER_MILLE = Map.of("CARD", 22L, "BANK_TRANSFER", 10L, "MOBILE", 35L);
    private static final int SETTLEMENT_DAYS = 2;
    private static final LocalTime SETTLEMENT_TIME = LocalTime.of(10, 0);

    private final OverridableClock clock;
    private final JoinMemberUseCase joinMember;
    private final PostLedgerTransactionUseCase postTransaction;
    private final ReverseLedgerTransactionUseCase reverseTransaction;
    private final CreateOrderUseCase createOrder;
    private final ChangeOrderStatusUseCase changeOrderStatus;

    public DemoDataScenario(OverridableClock clock, JoinMemberUseCase joinMember,
                            PostLedgerTransactionUseCase postTransaction,
                            ReverseLedgerTransactionUseCase reverseTransaction,
                            CreateOrderUseCase createOrder, ChangeOrderStatusUseCase changeOrderStatus) {
        this.clock = clock;
        this.joinMember = joinMember;
        this.postTransaction = postTransaction;
        this.reverseTransaction = reverseTransaction;
        this.createOrder = createOrder;
        this.changeOrderStatus = changeOrderStatus;
    }

    /** 지난달 1일부터 {@code now} 까지의 데이터를 만든다. 같은 {@code randomSeed} 와 {@code now} 면 같은 데이터가 나온다. */
    public Result run(Instant now, long randomSeed) {
        Simulation simulation = new Simulation(now, new Random(randomSeed));
        simulation.run();
        Result result = new Result(simulation.start, now, simulation.buyers.size() + simulation.sellers.size(),
                simulation.orders, simulation.failures);
        log.info("demo data generated: {}", result);
        return result;
    }

    /**
     * @param failures 실패한 사건 수 (경고 로그에 남는다)
     */
    public record Result(Instant from, Instant to, int members, int orders, int failures) {
    }

    /** 사건을 시각 순으로 실행한다. 사건이 다음 사건을 예약할 수 있다. */
    private final class Simulation {

        private final Instant now;
        private final Random random;
        private final YearMonth previousMonth;
        private final Instant start;
        private final PriorityQueue<Event> queue = new PriorityQueue<>();
        private long sequence;

        private final List<Long> buyers = new ArrayList<>();
        private final List<Long> sellers = new ArrayList<>();
        /** 구매자별로 지금 쓸 수 있는 예치금 (주문에 예치금을 얼마나 쓸지 정할 때 쓴다) */
        private final Map<Long, Long> deposits = new HashMap<>();
        /** (결제수단, 결제일) 별 정산할 금액 */
        private final Map<String, Long> settlementBuckets = new HashMap<>();
        private final Set<String> settled = new HashSet<>();

        private int orders;
        private int failures;

        Simulation(Instant now, Random random) {
            this.now = now;
            this.random = random;
            this.previousMonth = YearMonth.from(now.atZone(ZONE)).minusMonths(1);
            this.start = previousMonth.atDay(1).atStartOfDay(ZONE).toInstant();
        }

        void run() {
            LocalDate firstDay = previousMonth.atDay(1);
            LocalDate today = now.atZone(ZONE).toLocalDate();

            schedule(at(firstDay, 9, 0), "members", this::joinMembers);
            schedule(at(firstDay, 10, 0), "initial charges", this::initialCharges);
            schedule(at(firstDay.plusDays(2), 14, 20), "duplicate charge", this::duplicateChargeAndReverse);
            for (LocalDate day = firstDay.plusDays(7); !day.isAfter(today); day = day.plusDays(7)) {
                schedule(at(day, 11, random.nextInt(50)), "top-up", this::topUpCharge);
            }
            for (LocalDate day = firstDay; !day.isAfter(today); day = day.plusDays(1)) {
                int count = 1 + random.nextInt(3);
                for (int i = 0; i < count; i++) {
                    schedule(at(day, 9 + random.nextInt(13), random.nextInt(60)), "order", this::newOrder);
                }
                for (String method : METHODS) {
                    LocalDate paidOn = day;
                    schedule(paidOn.plusDays(SETTLEMENT_DAYS).atTime(SETTLEMENT_TIME).atZone(ZONE).toInstant(),
                            "settlement", () -> settle(method, paidOn));
                }
            }
            LocalDate lastDay = previousMonth.atEndOfMonth();
            schedule(at(lastDay, 23, 50), "month-end accrual", this::accruePgFees);

            while (!queue.isEmpty()) {
                Event event = queue.poll();
                try {
                    clock.at(event.time(), () -> {
                        event.action().run();
                        return null;
                    });
                } catch (RuntimeException e) {
                    failures++;
                    log.warn("demo data: {} 실패 ({}): {}", event.label(), event.time(), e.getMessage());
                }
            }
        }

        // ---------------------------------------------------------------- 회원·예치금

        private void joinMembers() {
            for (int i = 1; i <= 6; i++) {
                long id = joinMember.join(new JoinMemberAppRequest("buyer" + i + "@seed.example.com")).id();
                buyers.add(id);
                deposits.put(id, 0L);
            }
            for (int i = 1; i <= 4; i++) {
                sellers.add(joinMember.join(new JoinMemberAppRequest("seller" + i + "@seed.example.com")).id());
            }
        }

        private void initialCharges() {
            long[] amounts = {100_000, 200_000, 300_000, 500_000};
            for (long buyer : buyers) {
                charge(buyer, amounts[random.nextInt(amounts.length)], "예치금 충전");
            }
        }

        private void topUpCharge() {
            long buyer = pick(buyers);
            charge(buyer, (5 + random.nextInt(16)) * 10_000L, "예치금 추가 충전");
        }

        /** 같은 충전을 두 번 기록했다가 역분개로 되돌린 경우 */
        private void duplicateChargeAndReverse() {
            long buyer = buyers.get(0);
            long transactionId = charge(buyer, 100_000, "예치금 충전 (중복 기록)");
            deposits.merge(buyer, -100_000L, Long::sum);    // 되돌릴 돈이라 주문에 쓰지 않는다
            Instant later = clock.instant().plus(Duration.ofHours(2));
            schedule(later, "reverse duplicate charge", () -> {
                reverseTransaction.reverse(new ReverseLedgerTransactionAppRequest(transactionId, later, "중복 충전 취소"));
            });
        }

        private long charge(long buyer, long amount, String memo) {
            Instant time = clock.instant();
            String eventId = "seed-charge:" + buyer + ":" + time.toEpochMilli();
            long id = postTransaction.post(new PostLedgerTransactionAppRequest("DEPOSIT_CHARGED", eventId,
                    "deposit:" + buyer, time, amount, buyer, null, memo)).transaction().transactionId();
            deposits.merge(buyer, amount, Long::sum);
            return id;
        }

        // ---------------------------------------------------------------- 주문

        private void newOrder() {
            long buyer = pick(buyers);
            long seller = pick(sellers);
            String method = pickMethod();
            long total = random.nextInt(10) == 0
                    ? (15 + random.nextInt(16)) * 10_000L          // 가끔 15만 ~ 30만
                    : (1 + random.nextInt(20)) * 5_000L;           // 5천 ~ 10만
            long deposit = depositFor(buyer, total);
            long payment = total - deposit;

            long no = createOrder.create(new CreateOrderAppRequest(buyer, seller, method, payment, deposit)).no();
            orders++;
            if (deposit > 0) {
                deposits.merge(buyer, -deposit, Long::sum);
            }
            DemoOrder order = new DemoOrder(no, buyer, seller, method, payment, deposit);

            int scenario = random.nextInt(100);
            if (scenario < 7) {
                return;                                             // 결제하지 않고 남은 주문
            }
            if (scenario < 15) {
                after(minutes(30, 180), "cancel before payment", () -> cancelBeforePayment(order));
                return;
            }
            after(minutes(5, 30), "pay", () -> {
                pay(order);
                if (scenario < 25) {
                    after(minutes(60, 20 * 60), "cancel after payment", () -> cancelAfterPayment(order));
                } else if (scenario < 30) {
                    after(minutes(12 * 60, 30 * 60), "prepare", () -> {
                        change(order, order.seller, "PREPARING", "상품 준비 시작");
                        after(minutes(60, 6 * 60), "cancel while preparing",
                                () -> cancelAfterPayment(order));
                    });
                } else {
                    after(minutes(12 * 60, 30 * 60), "prepare", () -> ship(order));
                }
            });
        }

        private void ship(DemoOrder order) {
            change(order, order.seller, "PREPARING", "상품 준비 시작");
            after(minutes(24 * 60, 48 * 60), "ship", () -> {
                change(order, order.seller, "SHIPPING", "택배 발송");
                after(minutes(24 * 60, 72 * 60), "deliver", () -> {
                    change(order, order.seller, "DELIVERED", "배송 완료");
                    if (random.nextInt(100) < 85) {
                        after(minutes(24 * 60, 96 * 60), "confirm",
                                () -> change(order, order.buyer, "CONFIRMED", "구매확정"));
                    } else {
                        after(minutes(24 * 60, 48 * 60), "return request", () -> {
                            change(order, order.buyer, "RETURN_REQUESTED", "단순 변심");
                            after(minutes(24 * 60, 72 * 60), "returned",
                                    () -> change(order, order.seller, "RETURNED", "반품 회수 완료"));
                        });
                    }
                });
            });
        }

        private void pay(DemoOrder order) {
            change(order, order.buyer, "PAID", "결제 완료");
            if (order.payment > 0) {
                order.paidOn = today();
                settlementBuckets.merge(bucket(order.method, order.paidOn), order.payment, Long::sum);
            }
        }

        private void cancelBeforePayment(DemoOrder order) {
            change(order, order.buyer, "CANCELLED", "결제 전 주문 취소");
            if (order.deposit > 0) {
                deposits.merge(order.buyer, order.deposit, Long::sum);
            }
        }

        /**
         * 결제 후 취소. 카드·휴대폰은 승인 취소라 PG 에서 받을 돈이 준다: 아직 정산 전이면 그 결제일 몫에서,
         * 이미 정산했으면 취소한 날 정산에서 뺀다. 계좌이체는 이미 받은 돈이라 구매자 예치금으로 돌려주고 정산은 그대로다.
         */
        private void cancelAfterPayment(DemoOrder order) {
            change(order, order.buyer, "CANCELLED", "결제 후 주문 취소");
            long refundedToDeposit = order.deposit;
            if (order.payment > 0) {
                if ("BANK_TRANSFER".equals(order.method)) {
                    refundedToDeposit += order.payment;
                } else {
                    String paidBucket = bucket(order.method, order.paidOn);
                    String target = settled.contains(paidBucket) ? bucket(order.method, today()) : paidBucket;
                    settlementBuckets.merge(target, -order.payment, Long::sum);
                }
            }
            deposits.merge(order.buyer, refundedToDeposit, Long::sum);
        }

        private void change(DemoOrder order, long memberId, String status, String reason) {
            changeOrderStatus.changeStatus(new ChangeOrderStatusAppRequest(order.no, memberId, status, reason));
        }

        /** 예치금은 45% 미사용, 35% 일부, 20% 전액. 잔액이 모자라면 쓰지 않는다. */
        private long depositFor(long buyer, long total) {
            long available = deposits.getOrDefault(buyer, 0L);
            int mode = random.nextInt(100);
            long wanted = mode < 45 ? 0 : mode < 80 ? total * (1 + random.nextInt(5)) / 10 / 1_000 * 1_000 : total;
            return wanted <= available ? wanted : 0;
        }

        // ---------------------------------------------------------------- PG 정산

        /** 결제일 +2일 10:00: 그날 결제분을 수수료를 떼고 입금. 받을 돈이 0 이하이면 다음 날 정산으로 넘긴다. */
        private void settle(String method, LocalDate paidOn) {
            String key = bucket(method, paidOn);
            settled.add(key);
            long amount = settlementBuckets.getOrDefault(key, 0L);
            if (amount <= 0) {
                if (amount < 0) {
                    settlementBuckets.merge(bucket(method, paidOn.plusDays(1)), amount, Long::sum);
                }
                return;
            }
            postTransaction.post(new PostLedgerTransactionAppRequest(method.equals("CARD")
                    ? "CREDIT_CARD_SETTLEMENT_RECEIVED" : method + "_SETTLEMENT_RECEIVED",
                    "seed-settlement:" + key, "settlement:" + key, clock.instant(), amount, null, null,
                    "PG 정산 입금 (" + paidOn + " 결제분)", false, pgFee(method, amount)));
        }

        /** 지난달 말 아직 정산되지 않은 지난달 결제분의 PG 수수료를 미지급비용으로 계상하고, 다음 달 1일에 자동 역분개 */
        private void accruePgFees() {
            long fee = 0;
            for (String method : METHODS) {
                for (int d = 0; d < SETTLEMENT_DAYS; d++) {
                    LocalDate paidOn = previousMonth.atEndOfMonth().minusDays(d);
                    long amount = settlementBuckets.getOrDefault(bucket(method, paidOn), 0L);
                    if (amount > 0) {
                        fee += pgFee(method, amount);
                    }
                }
            }
            if (fee <= 0) {
                return;
            }
            postTransaction.post(new PostLedgerTransactionAppRequest("ADJUSTING_ENTRY",
                    "seed-accrual:" + previousMonth + ":pg-fee", "period:" + previousMonth, clock.instant(), fee,
                    null, "ACCRUED_EXPENSE", previousMonth + " 말 미정산 결제분 PG 수수료", true, null));
        }

        private long pgFee(String method, long amount) {
            return amount * PG_FEE_PER_MILLE.get(method) / 1_000;
        }

        // ---------------------------------------------------------------- 도구

        private void schedule(Instant time, String label, Runnable action) {
            if (time.isBefore(start) || !time.isBefore(now)) {
                return;
            }
            queue.add(new Event(time, sequence++, label, action));
        }

        private void after(Duration delay, String label, Runnable action) {
            schedule(clock.instant().plus(delay), label, action);
        }

        private Duration minutes(int min, int max) {
            return Duration.ofMinutes(min + random.nextInt(max - min + 1));
        }

        private Instant at(LocalDate day, int hour, int minute) {
            return day.atTime(hour, minute).atZone(ZONE).toInstant();
        }

        private LocalDate today() {
            return clock.instant().atZone(ZONE).toLocalDate();
        }

        private String pickMethod() {
            int r = random.nextInt(100);
            return r < 50 ? "CARD" : r < 75 ? "BANK_TRANSFER" : "MOBILE";
        }

        private long pick(List<Long> ids) {
            return ids.get(random.nextInt(ids.size()));
        }

        private static String bucket(String method, LocalDate paidOn) {
            return method + ":" + paidOn;
        }
    }

    private record Event(Instant time, long sequence, String label, Runnable action) implements Comparable<Event> {
        @Override
        public int compareTo(Event other) {
            int byTime = time.compareTo(other.time);
            return byTime != 0 ? byTime : Long.compare(sequence, other.sequence);
        }
    }

    private static final class DemoOrder {
        private final long no;
        private final long buyer;
        private final long seller;
        private final String method;
        private final long payment;
        private final long deposit;
        private LocalDate paidOn;

        DemoOrder(long no, long buyer, long seller, String method, long payment, long deposit) {
            this.no = no;
            this.buyer = buyer;
            this.seller = seller;
            this.method = method;
            this.payment = payment;
            this.deposit = deposit;
        }
    }
}
