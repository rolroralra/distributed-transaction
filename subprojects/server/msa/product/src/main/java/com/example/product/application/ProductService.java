package com.example.product.application;

import com.example.common.exception.NotFoundException;
import com.example.common.retry.OptimisticLockRetry;
import com.example.product.application.dto.BuyProductCommand;
import com.example.product.application.dto.BuyProductResult;
import com.example.product.application.dto.ProductResult;
import com.example.product.domain.Product;
import com.example.product.infrastructure.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /**
     * 주문 상품 전체를 하나의 로컬 트랜잭션으로 구매한다. 하나라도 재고가 부족하면 전부 롤백된다.
     *
     * <p>동시 구매로 낙관적 락(@Version) 충돌이 발생하면 트랜잭션 바깥에서 재시도한다.
     * @see OptimisticLockRetry
     */
    @OptimisticLockRetry
    @Transactional
    public BuyProductResult buy(BuyProductCommand command) {
        long totalPrice = 0L;

        for (BuyProductCommand.Item item : command.items()) {
            Product product = findById(item.productId());

            totalPrice += product.calculatePrice(item.quantity());
            product.buy(item.quantity());
            productRepository.save(product);
        }

        return new BuyProductResult(totalPrice);
    }

    @Transactional(readOnly = true)
    public ProductResult getProduct(Long productId) {
        return ProductResult.from(findById(productId));
    }

    private Product findById(Long productId) {
        return productRepository.findById(productId)
            .orElseThrow(() -> new NotFoundException(Product.class));
    }
}
