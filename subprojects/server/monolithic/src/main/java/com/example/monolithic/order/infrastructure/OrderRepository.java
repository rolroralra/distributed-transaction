package com.example.monolithic.order.infrastructure;

import com.example.monolithic.order.domain.Order;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {

    /**
     * 주문과 주문상품을 한 번의 쿼리(fetch join)로 조회한다.
     */
    @EntityGraph(attributePaths = "items")
    Optional<Order> findWithItemsById(Long id);
}
