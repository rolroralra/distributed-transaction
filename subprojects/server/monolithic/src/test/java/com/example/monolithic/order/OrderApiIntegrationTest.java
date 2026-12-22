package com.example.monolithic.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.monolithic.order.domain.Order;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.ServletException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 실제 MySQL / Redis(Testcontainers) 위에서 주문 API 를 MockMvc 로 호출하는 통합 테스트. 스키마/초기 데이터는 application.yml
 * 의 spring.sql.init 설정(common 모듈의 sql/mysql/*.sql)으로 적재된다.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class OrderApiIntegrationTest {

    private static final long USER_ID = 1L;
    private static final long INITIAL_POINT = 10_000L;
    private static final long INITIAL_STOCK = 100L;
    private static final long PRODUCT_1_PRICE = 100L;
    private static final long PRODUCT_2_PRICE = 200L;

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
        .withDatabaseName("commerce_example")
        .withUsername("root")
        .withPassword("test");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(
        "redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redisTemplate;

    @BeforeEach
    void resetData() {
        jdbcTemplate.execute("DELETE FROM order_items");
        jdbcTemplate.execute("DELETE FROM orders");
        jdbcTemplate.update("UPDATE products SET quantity = ?", INITIAL_STOCK);
        jdbcTemplate.update("UPDATE points SET amount = ? WHERE user_id = ?", INITIAL_POINT,
            USER_ID);
    }

    @Nested
    @DisplayName("POST /order")
    class CreateOrder {

        @Test
        void 주문과_주문상품을_CREATED_상태로_저장한다() throws Exception {
            long orderId = createOrder(1L, 2L, 2L, 3L);

            assertThat(orderStatus(orderId)).isEqualTo("CREATED");
            assertThat(jdbcTemplate.queryForList(
                "SELECT product_id, quantity FROM order_items WHERE order_id = ? ORDER BY product_id",
                orderId))
                .extracting(row -> List.of(row.get("product_id"), row.get("quantity")))
                .containsExactly(List.of(1L, 2L), List.of(2L, 3L));
        }

        @Test
        void 주문_생성만으로는_재고와_포인트가_차감되지_않는다() throws Exception {
            createOrder(1L, 2L);

            assertThat(stock(1L)).isEqualTo(INITIAL_STOCK);
            assertThat(point()).isEqualTo(INITIAL_POINT);
        }
    }

    @Nested
    @DisplayName("POST /order/place")
    class PlaceOrder {

        @Test
        void 결제하면_재고와_포인트가_차감되고_주문이_COMPLETED_가_된다() throws Exception {
            long orderId = createOrder(1L, 2L, 2L, 3L);

            placeOrder(orderId).andExpect(status().isOk());

            assertThat(orderStatus(orderId)).isEqualTo("COMPLETED");
            assertThat(stock(1L)).isEqualTo(INITIAL_STOCK - 2);
            assertThat(stock(2L)).isEqualTo(INITIAL_STOCK - 3);
            assertThat(point()).isEqualTo(
                INITIAL_POINT - (2 * PRODUCT_1_PRICE + 3 * PRODUCT_2_PRICE));
            assertThat(redisTemplate.hasKey(lockKey(orderId))).isFalse();
        }

        @Test
        void 이미_완료된_주문을_다시_결제해도_중복_차감되지_않는다() throws Exception {
            long orderId = createOrder(1L, 1L);
            placeOrder(orderId).andExpect(status().isOk());

            placeOrder(orderId).andExpect(status().isOk());

            assertThat(stock(1L)).isEqualTo(INITIAL_STOCK - 1);
            assertThat(point()).isEqualTo(INITIAL_POINT - PRODUCT_1_PRICE);
        }

        @Test
        void 존재하지_않는_주문이면_예외가_발생하고_락은_해제된다() {
            long notExistOrderId = 999_999L;

            assertThatThrownBy(() -> placeOrder(notExistOrderId))
                .isInstanceOf(ServletException.class)
                .hasMessageContaining("%s not found", Order.class.getSimpleName());

            assertThat(redisTemplate.hasKey(lockKey(notExistOrderId))).isFalse();
        }

        @Test
        void 포인트가_부족하면_롤백되어_재고와_주문상태가_유지된다() throws Exception {
            long orderId = createOrder(2L, 51L); // 51 * 200 = 10,200 > 10,000

            assertThatThrownBy(() -> placeOrder(orderId))
                .isInstanceOf(ServletException.class)
                .hasRootCauseMessage("잔액이 부족합니다.");

            assertThat(orderStatus(orderId)).isEqualTo("CREATED");
            assertThat(stock(2L)).isEqualTo(INITIAL_STOCK);
            assertThat(point()).isEqualTo(INITIAL_POINT);
        }

        @Test
        void 동일_주문에_동시_결제_요청이_와도_한번만_차감된다() throws Exception {
            long orderId = createOrder(1L, 1L);
            int threadCount = 3;

            List<Boolean> results = runConcurrently(threadCount, () -> {
                try {
                    return placeOrder(orderId).andReturn().getResponse().getStatus() == 200;
                } catch (ServletException e) {
                    return false; // 락 획득 실패(LockAcquisitionException)
                }
            });

            assertThat(results).contains(true);
            assertThat(orderStatus(orderId)).isEqualTo("COMPLETED");
            assertThat(stock(1L)).isEqualTo(INITIAL_STOCK - 1);
            assertThat(point()).isEqualTo(INITIAL_POINT - PRODUCT_1_PRICE);
        }

        /**
         * 주문이 다르면 분산 락 키가 달라 동시에 실행된다. 같은 상품/포인트 row 를 갱신하므로
         * 나중에 커밋하는 쪽에서 @Version 충돌이 나고, @OptimisticLockRetry 로 새 트랜잭션에서 재실행되어 둘 다 성공한다.
         */
        @Test
        void 서로_다른_주문이_같은_상품을_동시에_결제하면_낙관적_락_충돌을_재시도해_모두_반영된다()
            throws Exception {
            List<Long> orderIds = List.of(createOrder(1L, 1L), createOrder(1L, 2L));
            AtomicInteger index = new AtomicInteger();

            List<Integer> statuses = runConcurrently(orderIds.size(), () ->
                placeOrder(orderIds.get(index.getAndIncrement())).andReturn().getResponse().getStatus());

            assertThat(statuses).containsOnly(200);
            assertThat(orderIds).allSatisfy(id -> assertThat(orderStatus(id)).isEqualTo("COMPLETED"));
            assertThat(stock(1L)).isEqualTo(INITIAL_STOCK - 3);
            assertThat(point()).isEqualTo(INITIAL_POINT - 3 * PRODUCT_1_PRICE);
        }
    }

    // ---------- helpers ----------

    /**
     * productId, quantity 쌍을 순서대로 받아 주문을 생성하고 orderId 를 반환한다.
     */
    private long createOrder(long... productIdAndQuantity) throws Exception {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < productIdAndQuantity.length; i += 2) {
            if (i > 0) {
                items.append(',');
            }
            items.append("{\"productId\":%d,\"quantity\":%d}"
                .formatted(productIdAndQuantity[i], productIdAndQuantity[i + 1]));
        }

        String response = postJson("/order", "{\"orderItems\":[" + items + "]}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.orderId").isNumber())
            .andReturn().getResponse().getContentAsString();

        return ((Number) JsonPath.read(response, "$.orderId")).longValue();
    }

    private ResultActions placeOrder(long orderId) throws Exception {
        return postJson("/order/place", "{\"orderId\":%d}".formatted(orderId));
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private String orderStatus(long orderId) {
        return jdbcTemplate.queryForObject("SELECT status FROM orders WHERE id = ?", String.class,
            orderId);
    }

    private long stock(long productId) {
        return jdbcTemplate.queryForObject("SELECT quantity FROM products WHERE id = ?", Long.class,
            productId);
    }

    private long point() {
        return jdbcTemplate.queryForObject("SELECT amount FROM points WHERE user_id = ?",
            Long.class, USER_ID);
    }

    private static String lockKey(long orderId) {
        return "order:monolithic:" + orderId;
    }

    private static <T> List<T> runConcurrently(int threadCount, Callable<T> task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return task.call();
                }));
            }
            ready.await();
            start.countDown();

            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return List.copyOf(results);
        } finally {
            executor.shutdownNow();
        }
    }
}
