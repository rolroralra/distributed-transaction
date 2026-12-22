package com.example.monolithic.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.common.lock.DistributedLockAspect;
import com.example.common.lock.LockAcquisitionException;
import com.example.common.lock.RedisLockService;
import com.example.monolithic.order.application.OrderService;
import com.example.monolithic.order.application.dto.CreateOrderCommand;
import com.example.monolithic.order.application.dto.CreateOrderResult;
import com.example.monolithic.order.application.dto.PlaceOrderCommand;
import jakarta.servlet.ServletException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * OrderController 웹 레이어 슬라이스 테스트.
 * OrderService / RedisLockService 는 mock 으로 대체하고, @DistributedLock AOP 는 실제로 적용한다.
 */
@WebMvcTest(OrderController.class)
@Import(OrderControllerTest.AopConfig.class)
class OrderControllerTest {

    private static final String LOCK_KEY_PREFIX = "order:monolithic:";

    @TestConfiguration
    @EnableAspectJAutoProxy
    @Import(DistributedLockAspect.class)
    static class AopConfig {
    }

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    OrderService orderService;

    @MockitoBean
    RedisLockService redisLockService;

    // @Nested 테스트 간에는 @MockitoBean 의 호출 기록이 자동 초기화되지 않으므로 명시적으로 reset 한다.
    @BeforeEach
    void resetMocks() {
        reset(orderService, redisLockService);
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Nested
    @DisplayName("POST /order")
    class CreateOrder {

        @Test
        void 주문을_생성하고_주문ID를_반환한다() throws Exception {
            when(orderService.createOrder(any())).thenReturn(new CreateOrderResult(10L));

            postJson("/order", """
                    {
                      "orderItems": [
                        { "productId": 1, "quantity": 2 },
                        { "productId": 2, "quantity": 3 }
                      ]
                    }
                    """)
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.orderId").value(10L));

            ArgumentCaptor<CreateOrderCommand> captor = ArgumentCaptor.forClass(CreateOrderCommand.class);
            verify(orderService).createOrder(captor.capture());
            assertThat(captor.getValue().orderItems()).containsExactly(
                    new CreateOrderCommand.OrderItem(1L, 2L),
                    new CreateOrderCommand.OrderItem(2L, 3L)
            );
        }

        @Test
        void 주문_생성에는_분산락을_사용하지_않는다() throws Exception {
            when(orderService.createOrder(any())).thenReturn(new CreateOrderResult(1L));

            postJson("/order", """
                    { "orderItems": [ { "productId": 1, "quantity": 1 } ] }
                    """)
                    .andExpect(status().isOk());

            verify(redisLockService, never()).tryLock(any(), anyLong(), any());
        }

        @Test
        void 잘못된_JSON_이면_400을_반환한다() throws Exception {
            postJson("/order", "{ invalid json")
                    .andExpect(status().isBadRequest());

            verify(orderService, never()).createOrder(any());
        }

        @Test
        void 지원하지_않는_ContentType_이면_415를_반환한다() throws Exception {
            mockMvc.perform(post("/order")
                            .contentType(MediaType.TEXT_PLAIN)
                            .content("orderItems"))
                    .andExpect(status().isUnsupportedMediaType());

            verify(orderService, never()).createOrder(any());
        }
    }

    @Nested
    @DisplayName("POST /order/place")
    class PlaceOrder {

        @Test
        void 주문ID_기반_키로_락을_잡고_결제를_수행한_뒤_락을_해제한다() throws Exception {
            when(redisLockService.tryLock(LOCK_KEY_PREFIX + 1, 3L, TimeUnit.SECONDS)).thenReturn(true);

            postJson("/order/place", """
                    { "orderId": 1 }
                    """)
                    .andExpect(status().isOk())
                    .andExpect(content().string(""));

            verify(orderService).placeOrder(new PlaceOrderCommand(1L));
            verify(redisLockService).releaseLock(LOCK_KEY_PREFIX + 1);
        }

        @Test
        void 락_획득에_실패하면_결제를_수행하지_않는다() throws Exception {
            when(redisLockService.tryLock(any(), anyLong(), any())).thenReturn(false);

            // 전역 예외 핸들러가 없으므로 예외가 ServletException 으로 감싸져 전파된다.
            assertThatThrownBy(() -> postJson("/order/place", """
                    { "orderId": 1 }
                    """))
                    .isInstanceOf(ServletException.class)
                    .hasCauseInstanceOf(LockAcquisitionException.class);

            verify(orderService, never()).placeOrder(any());
            verify(redisLockService, never()).releaseLock(any());
        }

        @Test
        void 결제_중_예외가_발생해도_락을_해제한다() throws Exception {
            when(redisLockService.tryLock(any(), anyLong(), any())).thenReturn(true);
            doThrow(new RuntimeException("주문정보가 존재하지 않습니다."))
                    .when(orderService).placeOrder(any());

            assertThatThrownBy(() -> postJson("/order/place", """
                    { "orderId": 99 }
                    """))
                    .isInstanceOf(ServletException.class)
                    .hasRootCauseMessage("주문정보가 존재하지 않습니다.");

            verify(redisLockService).releaseLock(LOCK_KEY_PREFIX + 99);
        }

        @Test
        void 잘못된_JSON_이면_락을_잡지_않고_400을_반환한다() throws Exception {
            postJson("/order/place", "{ invalid json")
                    .andExpect(status().isBadRequest());

            verify(redisLockService, never()).tryLock(any(), anyLong(), any());
            verify(orderService, never()).placeOrder(any());
        }
    }
}
