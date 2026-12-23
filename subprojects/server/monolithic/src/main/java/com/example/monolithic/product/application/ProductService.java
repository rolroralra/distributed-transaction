package com.example.monolithic.product.application;

import com.example.common.exception.NotFoundException;
import com.example.monolithic.product.domain.Product;
import com.example.monolithic.product.infrastructure.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;

    @Transactional
    public Long buy(Long productId, Long quantity) {
        // Product 조회 및 존재 여부 확인
        Product product = productRepository.findById(productId)
            .orElseThrow(() -> new NotFoundException(Product.class));

        // 총 가격 계산 후, 재고 차감
        Long totalPrice = product.calculatePrice(quantity);
        product.buy(quantity);

        productRepository.save(product);

        return totalPrice;
    }
}
