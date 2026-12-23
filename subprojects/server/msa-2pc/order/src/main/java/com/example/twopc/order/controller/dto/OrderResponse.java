package com.example.twopc.order.controller.dto;

import com.example.twopc.order.application.dto.OrderResult;

public record OrderResponse(Long orderId, String status) {

    public static OrderResponse from(OrderResult result) {
        return new OrderResponse(result.orderId(), result.status());
    }
}
