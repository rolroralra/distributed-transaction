package com.example.product.application.dto;

import java.util.List;

public record BuyProductCommand(List<Item> items) {

    public BuyProductCommand {
        items = List.copyOf(items);
    }

    public record Item(Long productId, Long quantity) {

    }
}
