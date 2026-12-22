package com.example.order.infrastructure.client.dto;

import java.util.List;

public record ProductBuyRequest(List<Item> items) {

    public ProductBuyRequest {
        items = List.copyOf(items);
    }

    public record Item(Long productId, Long quantity) {

    }
}
