package com.example.twopc.order.controller;

import com.example.common.lock.DistributedLock;
import com.example.twopc.order.application.OrderService;
import com.example.twopc.order.application.dto.CreateOrderResult;
import com.example.twopc.order.controller.dto.CreateOrderRequest;
import com.example.twopc.order.controller.dto.CreateOrderResponse;
import com.example.twopc.order.controller.dto.OrderResponse;
import com.example.twopc.order.controller.dto.PlaceOrderRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping("/order")
    public CreateOrderResponse createOrder(@Valid @RequestBody CreateOrderRequest request) {
        CreateOrderResult result = orderService.createOrder(request.toCreateOrderCommand());

        return new CreateOrderResponse(result.orderId());
    }

    /**
     * 같은 주문의 동시 결제는 분산 락으로 막고, 결제 자체의 원자성은 2PC(JTA) 로 보장한다.
     */
    @DistributedLock(key = "'order:msa-2pc:' + #request.orderId()")
    @PostMapping("/order/place")
    public void placeOrder(@Valid @RequestBody PlaceOrderRequest request) {
        orderService.placeOrder(request.toPlaceOrderCommand());
    }

    @GetMapping("/order/{orderId}")
    public OrderResponse getOrder(@PathVariable Long orderId) {
        return OrderResponse.from(orderService.getOrder(orderId));
    }
}
