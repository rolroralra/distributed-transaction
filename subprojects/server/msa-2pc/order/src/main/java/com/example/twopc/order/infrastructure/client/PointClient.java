package com.example.twopc.order.infrastructure.client;

import com.example.common.xa.XaBranchId;
import com.example.twopc.order.infrastructure.client.dto.PointPrepareUseRequest;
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

    /**
     * 2PC 1단계: 주어진 브랜치로 포인트 차감 + PREPARE 를 요청한다.
     */
    public void prepareUse(XaBranchId branchId, Long userId, Long amount) {
        RemoteCall.run(SERVICE_NAME, () -> restClient.post()
            .uri("/point/use/prepare")
            .contentType(MediaType.APPLICATION_JSON)
            .body(new PointPrepareUseRequest(branchId, userId, amount))
            .retrieve()
            .toBodilessEntity());
    }
}
