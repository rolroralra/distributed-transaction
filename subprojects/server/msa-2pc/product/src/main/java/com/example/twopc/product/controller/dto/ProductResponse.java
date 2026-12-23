package com.example.twopc.product.controller.dto;

import com.example.twopc.product.application.dto.ProductResult;

public record ProductResponse(Long productId, Long quantity, Long price) {

    public static ProductResponse from(ProductResult result) {
        return new ProductResponse(result.productId(), result.quantity(), result.price());
    }
}
