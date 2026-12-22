package com.example.order.application.dto;

import com.example.order.domain.Order;

public record OrderResult(Long orderId, String status) {

    public static OrderResult from(Order order) {
        return new OrderResult(order.getId(), order.getStatus().name());
    }
}
