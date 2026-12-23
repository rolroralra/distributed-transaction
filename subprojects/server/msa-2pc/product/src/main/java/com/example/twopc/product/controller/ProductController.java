package com.example.twopc.product.controller;

import com.example.twopc.product.application.ProductService;
import com.example.twopc.product.controller.dto.BuyProductResponse;
import com.example.twopc.product.controller.dto.PrepareBuyProductRequest;
import com.example.twopc.product.controller.dto.ProductResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    /**
     * 2PC 1단계: 재고 차감 + XA PREPARE. 확정은 코디네이터가 {@code POST /xa/commit} 으로 한다.
     */
    @PostMapping("/product/buy/prepare")
    public BuyProductResponse prepareBuy(@Valid @RequestBody PrepareBuyProductRequest request) {
        return BuyProductResponse.from(productService.prepareBuy(request.xid(), request.toCommand()));
    }

    @GetMapping("/product/{productId}")
    public ProductResponse getProduct(@PathVariable Long productId) {
        return ProductResponse.from(productService.getProduct(productId));
    }
}
