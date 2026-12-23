package com.example.monolithic.order.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

/**
 * 주문 Aggregate Root. OrderItem 의 생성/저장/삭제는 cascade 로 Order 에 위임한다.
 */
@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.CREATED;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    @Version
    @ColumnDefault("0")
    private Long version;

    public static Order create(List<OrderLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("주문 상품이 비어 있습니다.");
        }
        Order order = new Order();
        lines.forEach(line -> order.items.add(
            new OrderItem(order, line.productId(), line.quantity())));
        return order;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public boolean isCompleted() {
        return status == OrderStatus.COMPLETED;
    }

    public void complete() {
        status = OrderStatus.COMPLETED;
    }

    public enum OrderStatus {
        CREATED, COMPLETED
    }

    /**
     * 주문 생성 시 입력되는 (상품, 수량) 값.
     */
    public record OrderLine(Long productId, Long quantity) {

    }
}
