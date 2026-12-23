package com.example.twopc.order.controller.dto;

import com.example.twopc.order.application.dto.PlaceOrderCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PlaceOrderRequest(
    @NotNull @Positive Long orderId
) {

    public PlaceOrderCommand toPlaceOrderCommand() {
        return new PlaceOrderCommand(orderId);
    }
}
