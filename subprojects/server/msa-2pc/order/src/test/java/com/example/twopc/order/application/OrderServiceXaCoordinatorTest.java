package com.example.twopc.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.common.test.container.EnableMySQLContainer;
import com.example.common.test.container.EnableRedisContainer;
import com.example.twopc.order.application.dto.CreateOrderCommand;
import com.example.twopc.order.application.dto.PlaceOrderCommand;
import com.example.twopc.order.domain.Order;
import com.example.twopc.order.infrastructure.OrderRepository;
import com.example.twopc.order.infrastructure.client.ExternalServiceException;
import com.example.twopc.order.support.FakeXaParticipant;
import com.example.twopc.order.support.FakeXaParticipant.Request;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.jta.JtaTransactionManager;

/**
 * order(코디네이터)가 Atomikos JTA 트랜잭션으로 order DB 와 HTTP 참여자(product, point)를 2PC 로 조율하는지 검증한다.
 * order DB 는 실제 MySQL, 참여자는 요청을 기록하는 가짜 HTTP 서버다.
 */
@SpringBootTest(properties = {
    "spring.jpa.show-sql=false",
    "twopc.xa.atomikos.log-base-dir=build/atomikos-test-logs/${random.uuid}"
})
@EnableMySQLContainer
@EnableRedisContainer
class OrderServiceXaCoordinatorTest {

    private static final String PRODUCT_PREPARE = "/product/buy/prepare";
    private static final String POINT_PREPARE = "/point/use/prepare";
    private static final String COMMIT = "/xa/commit";
    private static final String ROLLBACK = "/xa/rollback";

    private static final FakeXaParticipant product = new FakeXaParticipant();
    private static final FakeXaParticipant point = new FakeXaParticipant();

    @DynamicPropertySource
    static void participantUrls(DynamicPropertyRegistry registry) {
        registry.add("services.product.url", product::baseUrl);
        registry.add("services.point.url", point::baseUrl);
    }

    @AfterAll
    static void stopParticipants() {
        product.close();
        point.close();
    }

    @Autowired
    OrderService orderService;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        product.reset();
        point.reset();
        orderRepository.deleteAll();
    }

    private Long createOrder() {
        return orderService.createOrder(new CreateOrderCommand(List.of(
            new CreateOrderCommand.OrderItem(1L, 1L),
            new CreateOrderCommand.OrderItem(2L, 2L)))).orderId();
    }

    private Order.OrderStatus statusOf(Long orderId) {
        return orderRepository.findById(orderId).orElseThrow().getStatus();
    }

    private static JsonNode xidOf(Request request) {
        return request.path().endsWith("/prepare") ? request.body().get("xid") : request.body();
    }

    private static List<String> paths(FakeXaParticipant participant) {
        return participant.requests().stream().map(Request::path).toList();
    }

    @Test
    void 트랜잭션_매니저는_JTA_트랜잭션_매니저다() {
        assertThat(transactionManager).isInstanceOf(JtaTransactionManager.class);
    }

    @Test
    void 모든_참여자가_prepare_에_성공하면_같은_브랜치로_commit_하고_주문을_완료한다() {
        product.respond(PRODUCT_PREPARE, 200, "{\"totalPrice\":500}");
        Long orderId = createOrder();

        orderService.placeOrder(new PlaceOrderCommand(orderId));

        assertThat(paths(product)).containsExactly(PRODUCT_PREPARE, COMMIT);
        assertThat(paths(point)).containsExactly(POINT_PREPARE, COMMIT);

        JsonNode productXid = xidOf(product.requestsTo(PRODUCT_PREPARE).get(0));
        JsonNode pointXid = xidOf(point.requestsTo(POINT_PREPARE).get(0));
        assertThat(xidOf(product.requestsTo(COMMIT).get(0))).isEqualTo(productXid);
        assertThat(xidOf(point.requestsTo(COMMIT).get(0))).isEqualTo(pointXid);

        // 하나의 글로벌 트랜잭션 안의 서로 다른 브랜치
        assertThat(productXid.get("globalTransactionId")).isEqualTo(pointXid.get("globalTransactionId"));
        assertThat(productXid.get("branchQualifier")).isNotEqualTo(pointXid.get("branchQualifier"));

        assertThat(point.requestsTo(POINT_PREPARE).get(0).body().get("amount").asLong()).isEqualTo(500L);
        assertThat(statusOf(orderId)).isEqualTo(Order.OrderStatus.COMPLETED);
    }

    /**
     * msa 모듈에서 재고만 차감되던 시나리오. 이미 PREPARE 된 product 브랜치도 rollback 된다.
     */
    @Test
    void 포인트_prepare_가_실패하면_이미_prepare_된_상품_브랜치를_rollback_한다() {
        product.respond(PRODUCT_PREPARE, 200, "{\"totalPrice\":12000}");
        point.respond(POINT_PREPARE, 409, "{\"code\":\"POINT_REJECTED\",\"message\":\"잔액이 부족합니다.\"}");
        point.respond(ROLLBACK, 404, "{\"code\":\"XA_UNKNOWN_BRANCH\",\"message\":\"unknown\"}");
        Long orderId = createOrder();

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderCommand(orderId)))
            .isInstanceOf(ExternalServiceException.class)
            .hasMessageContaining("잔액이 부족합니다.");

        assertThat(paths(product)).containsExactly(PRODUCT_PREPARE, ROLLBACK);
        assertThat(xidOf(product.requestsTo(ROLLBACK).get(0)))
            .isEqualTo(xidOf(product.requestsTo(PRODUCT_PREPARE).get(0)));
        assertThat(paths(point)).doesNotContain(COMMIT);
        assertThat(statusOf(orderId)).isEqualTo(Order.OrderStatus.CREATED);
    }

    @Test
    void 상품_prepare_가_실패하면_포인트는_호출하지_않고_전체를_rollback_한다() {
        product.respond(PRODUCT_PREPARE, 409, "{\"code\":\"PRODUCT_REJECTED\",\"message\":\"재고가 부족합니다.\"}");
        product.respond(ROLLBACK, 404, "{\"code\":\"XA_UNKNOWN_BRANCH\",\"message\":\"unknown\"}");
        Long orderId = createOrder();

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderCommand(orderId)))
            .isInstanceOf(ExternalServiceException.class);

        assertThat(paths(product)).containsExactly(PRODUCT_PREPARE, ROLLBACK);
        assertThat(point.requests()).isEmpty();
        assertThat(statusOf(orderId)).isEqualTo(Order.OrderStatus.CREATED);
    }

    @Test
    void 이미_완료된_주문은_참여자를_호출하지_않는다() {
        product.respond(PRODUCT_PREPARE, 200, "{\"totalPrice\":500}");
        Long orderId = createOrder();
        orderService.placeOrder(new PlaceOrderCommand(orderId));
        product.reset();
        point.reset();

        orderService.placeOrder(new PlaceOrderCommand(orderId));

        assertThat(product.requests()).isEmpty();
        assertThat(point.requests()).isEmpty();
    }
}
