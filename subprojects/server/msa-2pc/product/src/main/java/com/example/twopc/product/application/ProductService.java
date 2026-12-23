package com.example.twopc.product.application;

import com.example.common.exception.NotFoundException;
import com.example.common.xa.XaBranchId;
import com.example.common.xa.participant.XaBranchExecutor;
import com.example.twopc.product.application.dto.BuyProductCommand;
import com.example.twopc.product.application.dto.BuyProductResult;
import com.example.twopc.product.application.dto.ProductResult;
import com.example.twopc.product.domain.Product;
import com.example.twopc.product.infrastructure.ProductRepository;
import com.example.twopc.product.infrastructure.ProductXaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final XaBranchExecutor xaBranchExecutor;

    /**
     * 2PC 1단계. 코디네이터의 Xid 로 XA 브랜치를 열어 주문 상품 전체의 재고를 차감하고 PREPARE 한다.
     * 하나라도 실패하면 브랜치 전체가 롤백되고 예외가 전파된다.
     */
    public BuyProductResult prepareBuy(XaBranchId branchId, BuyProductCommand command) {
        long totalPrice = xaBranchExecutor.executeAndPrepare(branchId, jdbcTemplate -> {
            long sum = 0L;
            for (BuyProductCommand.Item item : command.items()) {
                long price = ProductXaRepository.findPrice(jdbcTemplate, item.productId());
                ProductXaRepository.decreaseStock(jdbcTemplate, item.productId(), item.quantity());
                sum += price * item.quantity();
            }
            return sum;
        });
        return new BuyProductResult(totalPrice);
    }

    @Transactional(readOnly = true)
    public ProductResult getProduct(Long productId) {
        return productRepository.findById(productId)
            .map(ProductResult::from)
            .orElseThrow(() -> new NotFoundException(Product.class));
    }
}
