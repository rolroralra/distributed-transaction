package com.example.point.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.common.exception.NotFoundException;
import com.example.common.exception.PointException;
import com.example.point.application.PointService;
import com.example.point.application.dto.PointResult;
import com.example.point.application.dto.UsePointCommand;
import com.example.point.domain.Point;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(PointController.class)
class PointControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PointService pointService;

    private ResultActions use(String body) throws Exception {
        return mockMvc.perform(post("/point/use")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    @Test
    void 포인트를_사용한다() throws Exception {
        use("""
            { "userId": 1, "amount": 500 }
            """)
            .andExpect(status().isOk());

        verify(pointService).use(new UsePointCommand(1L, 500L));
    }

    @Test
    void 금액이_0_이하이면_400을_반환한다() throws Exception {
        use("""
            { "userId": 1, "amount": 0 }
            """)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verify(pointService, never()).use(any());
    }

    @Test
    void 잔액이_부족하면_409를_반환한다() throws Exception {
        doThrow(new PointException("잔액이 부족합니다.")).when(pointService).use(any());

        use("""
            { "userId": 1, "amount": 50000 }
            """)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("POINT_REJECTED"))
            .andExpect(jsonPath("$.message").value("잔액이 부족합니다."));
    }

    @Test
    void 사용자_포인트가_없으면_404를_반환한다() throws Exception {
        doThrow(new NotFoundException(Point.class)).when(pointService).use(any());

        use("""
            { "userId": 99, "amount": 100 }
            """)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void 포인트를_조회한다() throws Exception {
        when(pointService.getPoint(1L)).thenReturn(new PointResult(1L, 10_000L));

        mockMvc.perform(get("/point/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(1))
            .andExpect(jsonPath("$.amount").value(10_000));
    }
}
