package com.example.order.application;

import com.example.common.exception.NotFoundException;
import com.example.order.application.dto.CreateOrderCommand;
import com.example.order.application.dto.CreateOrderResult;
import com.example.order.application.dto.OrderResult;
import com.example.order.application.dto.PlaceOrderCommand;
import com.example.order.domain.Order;
import com.example.order.domain.OrderItem;
import com.example.order.infrastructure.OrderItemRepository;
import com.example.order.infrastructure.OrderRepository;
import com.example.order.infrastructure.client.PointClient;
import com.example.order.infrastructure.client.ProductClient;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class OrderService {

    /**
     * monolithic 과 동일하게 사용자 식별은 생략하고 1번 사용자로 결제한다.
     */
    static final Long USER_ID = 1L;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductClient productClient;
    private final PointClient pointClient;

    public OrderService(
        OrderRepository orderRepository,
        OrderItemRepository orderItemRepository,
        ProductClient productClient,
        PointClient pointClient
    ) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productClient = productClient;
        this.pointClient = pointClient;
    }

    @Transactional
    public CreateOrderResult createOrder(CreateOrderCommand command) {
        Order order = orderRepository.save(new Order());
        List<OrderItem> orderItems = command.orderItems()
            .stream()
            .map(item -> new OrderItem(order.getId(), item.productId(), item.quantity()))
            .toList();

        orderItemRepository.saveAll(orderItems);

        return new CreateOrderResult(order.getId());
    }

    /**
     * 분산 트랜잭션 없이 상품 서비스 → 포인트 서비스 → 주문 완료 순서로 처리한다.
     *
     * <p>각 단계는 서비스별 로컬 트랜잭션으로만 보호된다. 따라서
     * <ul>
     *   <li>상품 구매(재고 차감) 성공 후 포인트 사용이 실패하면 차감된 재고는 되돌려지지 않는다.</li>
     *   <li>포인트 사용까지 성공한 뒤 주문 완료 저장이 실패하면 재고/포인트만 차감된 상태가 된다.</li>
     * </ul>
     * 이 불일치를 2PC / TCC / SAGA 모듈에서 각각의 방식으로 해결한다.
     *
     * <p>원격 호출 동안 DB 커넥션을 점유하지 않도록 메서드 전체를 트랜잭션으로 묶지 않는다.
     */
    public void placeOrder(PlaceOrderCommand command) {
        Order order = orderRepository.findById(command.orderId())
            .orElseThrow(() -> new NotFoundException(Order.class));

        if (order.isCompleted()) {
            return;
        }

        List<OrderItem> orderItems = orderItemRepository.findAllByOrderId(order.getId());

        long totalPrice = productClient.buy(orderItems);
        pointClient.use(USER_ID, totalPrice);

        order.complete();
        orderRepository.save(order);

        log.info("결제 완료. orderId={}, totalPrice={}", order.getId(), totalPrice);
    }

    @Transactional(readOnly = true)
    public OrderResult getOrder(Long orderId) {
        return orderRepository.findById(orderId)
            .map(OrderResult::from)
            .orElseThrow(() -> new NotFoundException(Order.class));
    }
}
