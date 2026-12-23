package com.example.monolithic.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.example.monolithic.order.domain.Order.OrderLine;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderTest {

    @Test
    void 주문_생성시_주문상품이_Order_에_연결되고_CREATED_상태다() {
        Order order = Order.create(List.of(new OrderLine(1L, 2L), new OrderLine(2L, 3L)));

        assertThat(order.getStatus()).isEqualTo(Order.OrderStatus.CREATED);
        assertThat(order.getItems())
            .extracting(OrderItem::getProductId, OrderItem::getQuantity)
            .containsExactly(tuple(1L, 2L), tuple(2L, 3L));
        assertThat(order.getItems()).allSatisfy(item -> assertThat(item.getOrder()).isSameAs(order));
    }

    @Test
    void 주문상품이_비어있으면_예외가_발생한다() {
        assertThatThrownBy(() -> Order.create(List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Order.create(null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 수량이_0_이하이거나_상품ID가_없으면_예외가_발생한다() {
        assertThatThrownBy(() -> Order.create(List.of(new OrderLine(1L, 0L))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Order.create(List.of(new OrderLine(null, 1L))))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 외부에서_주문상품_컬렉션을_수정할_수_없다() {
        Order order = Order.create(List.of(new OrderLine(1L, 1L)));

        assertThatThrownBy(() -> order.getItems().clear())
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void complete_하면_COMPLETED_상태가_된다() {
        Order order = Order.create(List.of(new OrderLine(1L, 1L)));

        order.complete();

        assertThat(order.isCompleted()).isTrue();
    }
}
