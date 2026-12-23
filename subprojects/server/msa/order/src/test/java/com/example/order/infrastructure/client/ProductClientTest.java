package com.example.order.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.order.domain.Order;
import com.example.order.domain.Order.OrderLine;
import com.example.order.domain.OrderItem;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest(value = ProductClient.class, properties = "services.product.url=http://product")
class ProductClientTest {

    @Autowired
    ProductClient productClient;

    @Autowired
    MockRestServiceServer server;

    private final List<OrderItem> orderItems = Order.create(List.of(
        new OrderLine(1L, 2L),
        new OrderLine(2L, 3L)
    )).getItems();

    @Test
    void 주문상품을_구매_요청하고_총_금액을_반환한다() {
        server.expect(requestTo("http://product/product/buy"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("""
                { "items": [ { "productId": 1, "quantity": 2 }, { "productId": 2, "quantity": 3 } ] }
                """))
            .andRespond(withSuccess("""
                { "totalPrice": 800 }
                """, MediaType.APPLICATION_JSON));

        assertThat(productClient.buy(orderItems)).isEqualTo(800L);
        server.verify();
    }

    @Test
    void 상품_서비스가_거절하면_응답_메시지와_상태를_담아_예외를_던진다() {
        server.expect(requestTo("http://product/product/buy"))
            .andRespond(withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                    { "code": "PRODUCT_REJECTED", "message": "재고가 부족합니다." }
                    """));

        assertThatThrownBy(() -> productClient.buy(orderItems))
            .isInstanceOfSatisfying(ExternalServiceException.class, e -> {
                assertThat(e.getService()).isEqualTo("product");
                assertThat(e.getDownstreamStatus()).contains(HttpStatus.CONFLICT);
                assertThat(e.getMessage()).contains("재고가 부족합니다.");
            });
    }

    @Test
    void 연결에_실패하면_상태_없이_예외를_던진다() {
        server.expect(requestTo("http://product/product/buy"))
            .andRespond(withException(new IOException("connection refused")));

        assertThatThrownBy(() -> productClient.buy(orderItems))
            .isInstanceOfSatisfying(ExternalServiceException.class,
                e -> assertThat(e.getDownstreamStatus()).isEmpty());
    }
}
