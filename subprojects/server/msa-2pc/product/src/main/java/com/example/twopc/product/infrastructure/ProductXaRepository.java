package com.example.twopc.product.infrastructure;

import com.example.common.exception.NotFoundException;
import com.example.common.exception.ProductException;
import com.example.twopc.product.domain.Product;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * XA 브랜치 커넥션에서 실행하는 재고 SQL.
 *
 * <p>브랜치는 JPA 영속성 컨텍스트 밖의 JDBC 커넥션이므로 SQL 로 직접 처리한다. 조건부 UPDATE 로 재고 검증과 차감을
 * 한 번에 수행하고, 갱신된 행은 브랜치가 commit / rollback 될 때까지 행 락이 유지된다.
 */
public final class ProductXaRepository {

    private ProductXaRepository() {
    }

    public static long findPrice(JdbcTemplate jdbcTemplate, Long productId) {
        List<Long> prices = jdbcTemplate.queryForList(
            "SELECT price FROM products WHERE id = ?", Long.class, productId);
        if (prices.isEmpty()) {
            throw new NotFoundException(Product.class);
        }
        return prices.get(0);
    }

    public static void decreaseStock(JdbcTemplate jdbcTemplate, Long productId, Long quantity) {
        int updated = jdbcTemplate.update(
            "UPDATE products SET quantity = quantity - ?, version = version + 1 WHERE id = ? AND quantity >= ?",
            quantity, productId, quantity);
        if (updated == 0) {
            throw new ProductException("재고가 부족합니다.");
        }
    }
}
