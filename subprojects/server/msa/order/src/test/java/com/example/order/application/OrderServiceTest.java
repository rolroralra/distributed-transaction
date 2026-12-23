package com.example.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.common.exception.NotFoundException;
import com.example.order.application.dto.PlaceOrderCommand;
import com.example.order.domain.Order;
import com.example.order.domain.OrderItem;
import com.example.order.infrastructure.OrderItemRepository;
import com.example.order.infrastructure.OrderRepository;
import com.example.order.infrastructure.client.ExternalServiceException;
import com.example.order.infrastructure.client.PointClient;
import com.example.order.infrastructure.client.ProductClient;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

class OrderServiceTest {

    private static final long ORDER_ID = 1L;

    private final OrderRepository orderRepository = mock(OrderRepository.class);
    private final OrderItemRepository orderItemRepository = mock(OrderItemRepository.class);
    private final ProductClient productClient = mock(ProductClient.class);
    private final PointClient pointClient = mock(PointClient.class);
    private final OrderService orderService =
        new OrderService(orderRepository, orderItemRepository, productClient, pointClient);

    private final List<OrderItem> orderItems = List.of(new OrderItem(ORDER_ID, 1L, 2L));

    private Order givenOrder() {
        Order order = new Order();
        when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(orderItemRepository.findAllByOrderId(any())).thenReturn(orderItems);
        return order;
    }

    @Test
    void 상품_구매_후_구매금액만큼_포인트를_사용하고_주문을_완료한다() {
        Order order = givenOrder();
        when(productClient.buy(orderItems)).thenReturn(200L);

        orderService.placeOrder(new PlaceOrderCommand(ORDER_ID));

        InOrder inOrder = inOrder(productClient, pointClient, orderRepository);
        inOrder.verify(productClient).buy(orderItems);
        inOrder.verify(pointClient).use(OrderService.USER_ID, 200L);
        inOrder.verify(orderRepository).save(order);
        assertThat(order.isCompleted()).isTrue();
    }

    @Test
    void 이미_완료된_주문은_외부_서비스를_호출하지_않는다() {
        Order order = givenOrder();
        order.complete();

        orderService.placeOrder(new PlaceOrderCommand(ORDER_ID));

        verify(productClient, never()).buy(any());
        verify(pointClient, never()).use(anyLong(), anyLong());
    }

    @Test
    void 상품_구매가_실패하면_포인트를_사용하지_않는다() {
        Order order = givenOrder();
        when(productClient.buy(any())).thenThrow(new ExternalServiceException(
            "product", HttpStatus.CONFLICT, "재고가 부족합니다.", null));

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderCommand(ORDER_ID)))
            .isInstanceOf(ExternalServiceException.class);

        verify(pointClient, never()).use(anyLong(), anyLong());
        assertThat(order.isCompleted()).isFalse();
    }

    /**
     * 분산 트랜잭션이 없기 때문에 생기는 불일치를 보여주는 테스트.
     * 상품 서비스의 재고 차감은 이미 커밋됐고 되돌리는 보상 호출도 없다.
     */
    @Test
    void 포인트_사용이_실패해도_이미_성공한_상품_구매는_되돌리지_않는다() {
        Order order = givenOrder();
        when(productClient.buy(orderItems)).thenReturn(200L);
        doThrow(new ExternalServiceException("point", HttpStatus.CONFLICT, "잔액이 부족합니다.", null))
            .when(pointClient).use(anyLong(), anyLong());

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderCommand(ORDER_ID)))
            .isInstanceOf(ExternalServiceException.class)
            .hasMessageContaining("잔액이 부족합니다.");

        verify(productClient).buy(orderItems);
        verify(orderRepository, never()).save(any());
        assertThat(order.isCompleted()).isFalse();
    }

    @Test
    void 주문이_없으면_예외가_발생한다() {
        when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderCommand(ORDER_ID)))
            .isInstanceOf(NotFoundException.class);
    }
}
