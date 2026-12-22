package com.example.product.application.dto;

import com.example.product.domain.Product;

public record ProductResult(Long productId, Long quantity, Long price) {

    public static ProductResult from(Product product) {
        return new ProductResult(product.getId(), product.getQuantity(), product.getPrice());
    }
}
