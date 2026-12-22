package com.example.product.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.common.exception.NotFoundException;
import com.example.common.exception.ProductException;
import com.example.product.application.dto.BuyProductCommand;
import com.example.product.application.dto.BuyProductResult;
import com.example.product.domain.Product;
import com.example.product.infrastructure.ProductRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProductServiceTest {

    private final ProductRepository productRepository = mock(ProductRepository.class);
    private final ProductService productService = new ProductService(productRepository);

    @Test
    void 여러_상품을_구매하면_재고를_차감하고_총_금액을_반환한다() {
        Product product1 = new Product(100L, 100L);
        Product product2 = new Product(100L, 200L);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product1));
        when(productRepository.findById(2L)).thenReturn(Optional.of(product2));

        BuyProductResult result = productService.buy(new BuyProductCommand(List.of(
            new BuyProductCommand.Item(1L, 2L),
            new BuyProductCommand.Item(2L, 3L)
        )));

        assertThat(result.totalPrice()).isEqualTo(2 * 100L + 3 * 200L);
        assertThat(product1.getQuantity()).isEqualTo(98L);
        assertThat(product2.getQuantity()).isEqualTo(97L);
    }

    @Test
    void 재고가_부족하면_예외가_발생한다() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(new Product(1L, 100L)));

        assertThatThrownBy(() -> productService.buy(new BuyProductCommand(List.of(
            new BuyProductCommand.Item(1L, 2L)
        ))))
            .isInstanceOf(ProductException.class)
            .hasMessage("재고가 부족합니다.");
    }

    @Test
    void 상품이_없으면_예외가_발생한다() {
        when(productRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.buy(new BuyProductCommand(List.of(
            new BuyProductCommand.Item(9L, 1L)
        ))))
            .isInstanceOf(NotFoundException.class);
    }
}
