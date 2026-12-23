package com.example.monolithic.order.application;

import com.example.common.exception.NotFoundException;
import com.example.common.retry.OptimisticLockRetry;
import com.example.monolithic.order.application.dto.CreateOrderCommand;
import com.example.monolithic.order.application.dto.CreateOrderResult;
import com.example.monolithic.order.application.dto.PlaceOrderCommand;
import com.example.monolithic.order.domain.Order;
import com.example.monolithic.order.domain.Order.OrderLine;
import com.example.monolithic.order.domain.OrderItem;
import com.example.monolithic.order.infrastructure.OrderRepository;
import com.example.monolithic.point.application.PointService;
import com.example.monolithic.product.application.ProductService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final PointService pointService;
    private final ProductService productService;

    @Transactional
    public CreateOrderResult createOrder(CreateOrderCommand command) {
        List<OrderLine> lines = command.orderItems()
            .stream()
            .map(item -> new OrderLine(item.productId(), item.quantity()))
            .toList();

        Order order = orderRepository.save(Order.create(lines));

        return new CreateOrderResult(order.getId());
    }

    /**
     * 재고/포인트 차감 중 낙관적 락(@Version) 충돌이 나면 트랜잭션 전체를 롤백하고 새 트랜잭션으로 다시 실행한다.
     * 재시도 Aspect 가 트랜잭션보다 바깥에서 동작하므로 매 시도마다 최신 재고/포인트/주문 상태를 다시 읽는다.
     */
    @OptimisticLockRetry
    @Transactional(rollbackFor = {RuntimeException.class, Error.class, InterruptedException.class})
    public void placeOrder(PlaceOrderCommand command) throws InterruptedException {
        Order order = orderRepository.findWithItemsById(command.orderId())
            .orElseThrow(() -> new NotFoundException(Order.class));

        if (order.isCompleted()) {
            return;
        }

        Long totalPrice = 0L;

        for (OrderItem item : order.getItems()) {
            Long price = productService.buy(item.getProductId(), item.getQuantity());
            totalPrice += price;
        }

        Long userId = 1L;
        pointService.use(userId, totalPrice);

        order.complete();
        orderRepository.save(order);

        log.info("결제 완료!!!");
        Thread.sleep(3000);
    }
}
