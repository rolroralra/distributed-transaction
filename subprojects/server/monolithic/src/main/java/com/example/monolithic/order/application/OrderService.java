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
     * 낙관적 락(@Version) 충돌이 발생하면, 재시도한다.
     * @see OptimisticLockRetry
     * @see com.example.common.retry.OptimisticLockRetryAspect
     */
    @OptimisticLockRetry
    @Transactional(rollbackFor = {RuntimeException.class, Error.class, InterruptedException.class})
    public void placeOrder(PlaceOrderCommand command) throws InterruptedException {
        // 주문 조회 및 존재 여부 확인
        Order order = orderRepository.findWithItemsById(command.orderId())
            .orElseThrow(() -> new NotFoundException(Order.class));

        // 현재 주문 상태 확인
        if (order.isCompleted()) {
            return;
        }

        // Product 확인 및 재고 차감
        Long totalPrice = 0L;
        for (OrderItem item : order.getItems()) {
            Long price = productService.buy(item.getProductId(), item.getQuantity());
            totalPrice += price;
        }

        // Point 사용
        Long userId = 1L;
        pointService.use(userId, totalPrice);

        // 주문 완료 처리
        order.complete();
        orderRepository.save(order);

        log.info("결제 완료!!!");
        Thread.sleep(3000);
    }
}
