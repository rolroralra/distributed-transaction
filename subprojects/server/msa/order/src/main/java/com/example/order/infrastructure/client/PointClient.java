package com.example.order.infrastructure.client;

import com.example.order.infrastructure.client.dto.PointUseRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class PointClient {

    static final String SERVICE_NAME = "point";

    private final RestClient restClient;

    public PointClient(RestClient.Builder builder, @Value("${services.point.url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public void use(Long userId, Long amount) {
        RemoteCall.run(SERVICE_NAME, () -> restClient.post()
            .uri("/point/use")
            .contentType(MediaType.APPLICATION_JSON)
            .body(new PointUseRequest(userId, amount))
            .retrieve()
            .toBodilessEntity());
    }
}
