package com.ledger.api.order.application;

import com.ledger.api.common.page.PageQuery;
import com.ledger.api.common.page.PageResult;
import com.ledger.api.order.application.port.out.OrderHistoryRepositoryPort;
import com.ledger.api.order.application.port.out.OrderRepositoryPort;
import com.ledger.api.order.domain.Order;
import com.ledger.api.order.domain.OrderHistory;
import com.ledger.api.order.domain.OrderNotFoundException;
import com.ledger.api.order.domain.OrderStatus;
import com.ledger.api.order.domain.PayMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Order 도메인 서비스.
 *
 * <p>주문(orders)과 변경 이력(order_histories)은 항상 함께 기록한다. 둘이 같은 트랜잭션에 묶이도록
 * 스스로 트랜잭션을 열지 않고 {@link Propagation#MANDATORY} 로 유스케이스의 트랜잭션에 참여만 한다.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepositoryPort orderRepository;
    private final OrderHistoryRepositoryPort historyRepository;
    private final Clock clock;

    public OrderService(OrderRepositoryPort orderRepository, OrderHistoryRepositoryPort historyRepository, Clock clock) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.clock = clock;
    }

    /**
     * 주문을 만들고 생성 이력을 남긴다. 판매자가 회원인지는 알지 못한다 (유스케이스가 확인한다).
     *
     * @param paymentAmount 결제수단으로 낼 금액
     * @param depositAmount 회원 예치금으로 낼 금액
     */
    public Order create(long buyerId, long sellerId, PayMethod payMethod, long paymentAmount, long depositAmount) {
        Order order = orderRepository.save(
                Order.create(buyerId, sellerId, payMethod, paymentAmount, depositAmount, Instant.now(clock)));
        historyRepository.save(OrderHistory.created(order));
        log.info("order created: no={}, buyerId={}, sellerId={}, amount={}, fee={}, depositAmount={}",
                order.getNo(), buyerId, sellerId, order.getAmount(), order.getFee(), order.getDepositAmount());
        return order;
    }

    /** 요청한 회원의 입장에서 상태를 바꾸고 변경 이력을 남긴다. 동시 변경은 하나만 성공한다. */
    public OrderStatusChange changeStatus(long orderNo, long memberId, OrderStatus to, String reason) {
        Order order = findById(orderNo);
        OrderStatus from = order.changeStatus(to, memberId, Instant.now(clock));
        Order saved = orderRepository.save(order);
        OrderHistory history = historyRepository.save(OrderHistory.changed(saved, from, memberId, reason));
        log.info("order status changed: no={}, {} -> {}, by={}", orderNo, from, to, memberId);
        return new OrderStatusChange(saved, from, history);
    }

    public Order findById(long orderNo) {
        return orderRepository.findById(orderNo)
                .orElseThrow(() -> new OrderNotFoundException(orderNo));
    }

    public PageResult<Order> findAll(PageQuery pageQuery) {
        return orderRepository.findAll(pageQuery);
    }

    public PageResult<OrderHistory> findAllHistories(PageQuery pageQuery) {
        return historyRepository.findAll(pageQuery);
    }

    /** 모든 주문과 변경 이력을 지운다. 데모 데이터 초기화에만 쓴다. */
    public void deleteAll() {
        historyRepository.deleteAll();
        orderRepository.deleteAll();
        log.info("all orders deleted");
    }
}
