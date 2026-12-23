package com.example.twopc.order.application.dto;

import java.util.List;

public record CreateOrderCommand(List<OrderItem> orderItems) {

    public CreateOrderCommand {
        orderItems = List.copyOf(orderItems);
    }

    public record OrderItem(Long productId, Long quantity) {

    }
}
