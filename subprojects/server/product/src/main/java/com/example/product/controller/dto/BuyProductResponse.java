package com.example.product.controller.dto;

import com.example.product.application.dto.BuyProductResult;

public record BuyProductResponse(Long totalPrice) {

    public static BuyProductResponse from(BuyProductResult result) {
        return new BuyProductResponse(result.totalPrice());
    }
}
