package com.example.order.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest(value = PointClient.class, properties = "services.point.url=http://point")
class PointClientTest {

    @Autowired
    PointClient pointClient;

    @Autowired
    MockRestServiceServer server;

    @Test
    void 포인트_사용을_요청한다() {
        server.expect(requestTo("http://point/point/use"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("""
                { "userId": 1, "amount": 800 }
                """))
            .andRespond(withSuccess());

        pointClient.use(1L, 800L);
        server.verify();
    }

    @Test
    void 포인트_서비스가_거절하면_예외를_던진다() {
        server.expect(requestTo("http://point/point/use"))
            .andRespond(withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                    { "code": "POINT_REJECTED", "message": "잔액이 부족합니다." }
                    """));

        assertThatThrownBy(() -> pointClient.use(1L, 800L))
            .isInstanceOfSatisfying(ExternalServiceException.class, e -> {
                assertThat(e.getService()).isEqualTo("point");
                assertThat(e.getDownstreamStatus()).contains(HttpStatus.CONFLICT);
                assertThat(e.getMessage()).contains("잔액이 부족합니다.");
            });
    }
}
