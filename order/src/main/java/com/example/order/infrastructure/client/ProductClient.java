package com.example.order.infrastructure.client;

import com.example.order.domain.OrderItem;
import com.example.order.infrastructure.client.dto.ProductBuyRequest;
import com.example.order.infrastructure.client.dto.ProductBuyResponse;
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
     * 주문 상품을 구매(재고 차감)하고 총 금액을 반환한다.
     */
    public long buy(List<OrderItem> orderItems) {
        ProductBuyRequest request = new ProductBuyRequest(
            orderItems.stream()
                .map(item -> new ProductBuyRequest.Item(item.getProductId(), item.getQuantity()))
                .toList()
        );

        ProductBuyResponse response = RemoteCall.execute(SERVICE_NAME, () -> restClient.post()
            .uri("/product/buy")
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
