package com.example.product.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.common.exception.ProductException;
import com.example.product.application.ProductService;
import com.example.product.application.dto.BuyProductCommand;
import com.example.product.application.dto.BuyProductResult;
import com.example.product.application.dto.ProductResult;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(ProductController.class)
class ProductControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProductService productService;

    private ResultActions buy(String body) throws Exception {
        return mockMvc.perform(post("/product/buy")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    @Test
    void 상품을_구매하고_총_금액을_반환한다() throws Exception {
        when(productService.buy(any())).thenReturn(new BuyProductResult(800L));

        buy("""
            { "items": [ { "productId": 1, "quantity": 2 }, { "productId": 2, "quantity": 3 } ] }
            """)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalPrice").value(800));

        verify(productService).buy(new BuyProductCommand(List.of(
            new BuyProductCommand.Item(1L, 2L),
            new BuyProductCommand.Item(2L, 3L)
        )));
    }

    @Test
    void 구매_상품이_비어있으면_400을_반환한다() throws Exception {
        buy("""
            { "items": [] }
            """)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verify(productService, never()).buy(any());
    }

    @Test
    void 수량이_0_이하이면_400을_반환한다() throws Exception {
        buy("""
            { "items": [ { "productId": 1, "quantity": 0 } ] }
            """)
            .andExpect(status().isBadRequest());

        verify(productService, never()).buy(any());
    }

    @Test
    void 재고가_부족하면_409를_반환한다() throws Exception {
        when(productService.buy(any())).thenThrow(new ProductException("재고가 부족합니다."));

        buy("""
            { "items": [ { "productId": 1, "quantity": 1000 } ] }
            """)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("PRODUCT_REJECTED"))
            .andExpect(jsonPath("$.message").value("재고가 부족합니다."));
    }

    @Test
    void 상품을_조회한다() throws Exception {
        when(productService.getProduct(1L)).thenReturn(new ProductResult(1L, 100L, 100L));

        mockMvc.perform(get("/product/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.productId").value(1))
            .andExpect(jsonPath("$.quantity").value(100))
            .andExpect(jsonPath("$.price").value(100));
    }
}
