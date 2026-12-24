package com.example.twopc.order.application;

import com.example.common.exception.NotFoundException;
import com.example.common.xa.coordinator.XaParticipants;
import com.example.twopc.order.application.dto.CreateOrderCommand;
import com.example.twopc.order.application.dto.CreateOrderResult;
import com.example.twopc.order.application.dto.OrderResult;
import com.example.twopc.order.application.dto.PlaceOrderCommand;
import com.example.twopc.order.domain.Order;
import com.example.twopc.order.domain.Order.OrderLine;
import com.example.twopc.order.infrastructure.OrderRepository;
import com.example.twopc.order.infrastructure.client.PointClient;
import com.example.twopc.order.infrastructure.client.ProductClient;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    /**
     * monolithic / msa 와 동일하게 사용자 식별은 생략하고 1번 사용자로 결제한다.
     */
    static final Long USER_ID = 1L;

    /**
     * XA 참여자 이름. application.yml 의 {@code twopc.xa.coordinator.participants} 키와 같아야 한다.
     */
    static final String PRODUCT_PARTICIPANT = "productParticipant";
    static final String POINT_PARTICIPANT = "pointParticipant";

    private final OrderRepository orderRepository;
    private final XaParticipants xaParticipants;
    private final ProductClient productClient;
    private final PointClient pointClient;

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
     * Atomikos 가 코디네이터인 하나의 JTA 트랜잭션으로 결제한다.
     *
     * <ol>
     *   <li>1단계: product / point 서비스에 브랜치 Xid 를 넘겨 작업 + XA PREPARE 를 요청한다.
     *       order DB 변경(주문 완료)도 같은 트랜잭션의 브랜치다.</li>
     *   <li>메서드가 정상 종료되면 Atomikos 가 order DB 를 PREPARE 하고, 모든 브랜치가 찬성이면 결정을 트랜잭션 로그에
     *       남긴 뒤 order DB 와 각 서비스의 {@code /xa/commit} 을 호출한다.</li>
     *   <li>어느 단계에서든 예외가 나면 order DB 와 각 서비스의 {@code /xa/rollback} 을 호출한다.</li>
     * </ol>
     *
     * <p>msa 모듈과 달리 각 서비스가 자기 DB 만 다루면서도 "재고만 차감되고 포인트는 그대로" 같은 불일치가 생기지 않는다.
     */
    @Transactional
    public void placeOrder(PlaceOrderCommand command) {
        Order order = orderRepository.findWithItemsById(command.orderId())
            .orElseThrow(() -> new NotFoundException(Order.class));

        if (order.isCompleted()) {
            return;
        }

        long totalPrice = xaParticipants.prepare(PRODUCT_PARTICIPANT,
            branchId -> productClient.prepareBuy(branchId, order.getItems()));

        xaParticipants.prepare(POINT_PARTICIPANT, branchId -> {
            pointClient.prepareUse(branchId, USER_ID, totalPrice);
            return null;
        });

        order.complete();
        orderRepository.save(order);

        log.info("결제 1단계 완료, 커밋 진행. orderId={}, totalPrice={}", order.getId(), totalPrice);
    }

    @Transactional(readOnly = true)
    public OrderResult getOrder(Long orderId) {
        return orderRepository.findById(orderId)
            .map(OrderResult::from)
            .orElseThrow(() -> new NotFoundException(Order.class));
    }
}
