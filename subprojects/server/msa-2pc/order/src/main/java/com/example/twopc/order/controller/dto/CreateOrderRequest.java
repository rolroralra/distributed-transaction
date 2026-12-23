package com.example.twopc.order.controller.dto;

import com.example.twopc.order.application.dto.CreateOrderCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record CreateOrderRequest(
    @NotEmpty List<@Valid OrderItem> orderItems
) {

    public CreateOrderCommand toCreateOrderCommand() {
        return new CreateOrderCommand(
            orderItems.stream()
                .map(item -> new CreateOrderCommand.OrderItem(item.productId(), item.quantity()))
                .toList()
        );
    }

    public record OrderItem(
        @NotNull @Positive Long productId,
        @NotNull @Positive Long quantity
    ) {

    }
}
