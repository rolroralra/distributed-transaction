package com.example.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.common.lock.DistributedLockAspect;
import com.example.common.lock.RedisLockService;
import com.example.order.application.OrderService;
import com.example.order.application.dto.CreateOrderCommand;
import com.example.order.application.dto.CreateOrderResult;
import com.example.order.application.dto.OrderResult;
import com.example.order.application.dto.PlaceOrderCommand;
import com.example.order.infrastructure.client.ExternalServiceException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(OrderController.class)
@Import(OrderControllerTest.AopConfig.class)
class OrderControllerTest {

    private static final String LOCK_KEY = "order:msa:1";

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

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private ResultActions placeOrder() throws Exception {
        return postJson("/order/place", """
            { "orderId": 1 }
            """);
    }

    @Test
    void 주문을_생성한다() throws Exception {
        when(orderService.createOrder(any())).thenReturn(new CreateOrderResult(1L));

        postJson("/order", """
            { "orderItems": [ { "productId": 1, "quantity": 2 } ] }
            """)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.orderId").value(1));

        verify(orderService).createOrder(
            new CreateOrderCommand(List.of(new CreateOrderCommand.OrderItem(1L, 2L))));
    }

    @Test
    void 주문상품이_비어있으면_400을_반환한다() throws Exception {
        postJson("/order", """
            { "orderItems": [] }
            """)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void 주문ID_기반_키로_락을_잡고_결제한_뒤_락을_해제한다() throws Exception {
        when(redisLockService.tryLock(LOCK_KEY, 3L, RedisLockService.DEFAULT_LEASE_TIME, TimeUnit.SECONDS)).thenReturn(true);

        placeOrder().andExpect(status().isOk());

        verify(orderService).placeOrder(new PlaceOrderCommand(1L));
        verify(redisLockService).releaseLock(LOCK_KEY);
    }

    @Test
    void 주문ID가_없으면_락을_잡지_않고_400을_반환한다() throws Exception {
        postJson("/order/place", "{}")
            .andExpect(status().isBadRequest());

        verify(redisLockService, never()).tryLock(any(), anyLong(), anyLong(), any());
    }

    @Test
    void 락_획득에_실패하면_409를_반환한다() throws Exception {
        when(redisLockService.tryLock(any(), anyLong(), anyLong(), any())).thenReturn(false);

        placeOrder()
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("LOCK_CONFLICT"));

        verify(orderService, never()).placeOrder(any());
    }

    @Test
    void 외부_서비스가_거절하면_409와_실패한_서비스를_반환한다() throws Exception {
        when(redisLockService.tryLock(any(), anyLong(), anyLong(), any())).thenReturn(true);
        doThrow(new ExternalServiceException("point", HttpStatus.CONFLICT, "잔액이 부족합니다.", null))
            .when(orderService).placeOrder(any());

        placeOrder()
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("POINT_FAILED"))
            .andExpect(jsonPath("$.message").value("[point] 잔액이 부족합니다."));

        verify(redisLockService).releaseLock(LOCK_KEY);
    }

    @Test
    void 외부_서비스가_5xx_면_502를_반환한다() throws Exception {
        when(redisLockService.tryLock(any(), anyLong(), anyLong(), any())).thenReturn(true);
        doThrow(new ExternalServiceException("product", HttpStatus.INTERNAL_SERVER_ERROR, "error", null))
            .when(orderService).placeOrder(any());

        placeOrder().andExpect(status().isBadGateway());
    }

    @Test
    void 외부_서비스에_연결할_수_없으면_503을_반환한다() throws Exception {
        when(redisLockService.tryLock(any(), anyLong(), anyLong(), any())).thenReturn(true);
        doThrow(new ExternalServiceException("product", null, "서비스에 연결할 수 없습니다.", null))
            .when(orderService).placeOrder(any());

        placeOrder().andExpect(status().isServiceUnavailable());
    }

    @Test
    void 주문을_조회한다() throws Exception {
        when(orderService.getOrder(1L)).thenReturn(new OrderResult(1L, "COMPLETED"));

        mockMvc.perform(get("/order/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"));
    }
}
