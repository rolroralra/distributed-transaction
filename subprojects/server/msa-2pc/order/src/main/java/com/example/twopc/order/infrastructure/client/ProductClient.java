package com.example.twopc.order.infrastructure.client;

import com.example.common.xa.XaBranchId;
import com.example.twopc.order.domain.OrderItem;
import com.example.twopc.order.infrastructure.client.dto.ProductBuyResponse;
import com.example.twopc.order.infrastructure.client.dto.ProductPrepareBuyRequest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ProductClient {

    static final String SERVICE_NAME = "product";

    private final RestClient restClient;

    public ProductClient(RestClient.Builder builder, @Value("${services.product.url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    /**
     * 2PC 1단계: 주어진 브랜치로 재고 차감 + PREPARE 를 요청하고 총 금액을 반환한다.
     */
    public long prepareBuy(XaBranchId branchId, List<OrderItem> orderItems) {
        ProductPrepareBuyRequest request = new ProductPrepareBuyRequest(
            branchId,
            orderItems.stream()
                .map(item -> new ProductPrepareBuyRequest.Item(item.getProductId(), item.getQuantity()))
                .toList()
        );

        ProductBuyResponse response = RemoteCall.execute(SERVICE_NAME, () -> restClient.post()
            .uri("/product/buy/prepare")
            .contentType(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve()
            .body(ProductBuyResponse.class));

        if (response == null || response.totalPrice() == null) {
            throw new ExternalServiceException(SERVICE_NAME, null, "응답 본문이 비어 있습니다.", null);
        }
        return response.totalPrice();
    }
}
