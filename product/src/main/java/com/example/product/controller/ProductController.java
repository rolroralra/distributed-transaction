package com.example.product.controller;

import com.example.product.application.ProductService;
import com.example.product.controller.dto.BuyProductRequest;
import com.example.product.controller.dto.BuyProductResponse;
import com.example.product.controller.dto.ProductResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping("/product/buy")
    public BuyProductResponse buy(@Valid @RequestBody BuyProductRequest request) {
        return BuyProductResponse.from(productService.buy(request.toCommand()));
    }

    @GetMapping("/product/{productId}")
    public ProductResponse getProduct(@PathVariable Long productId) {
        return ProductResponse.from(productService.getProduct(productId));
    }
}
