package com.example.twopc.order.config;

import com.example.common.xa.coordinator.XaParticipantClient;
import com.example.twopc.order.infrastructure.xa.RemoteXaParticipantRegistry;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.web.client.RestClient;

/**
 * HTTP XA 참여자(product, point)를 Atomikos 에 리소스로 등록한다.
 */
@Configuration(proxyBeanMethods = false)
public class XaParticipantsConfig {

    public static final String PRODUCT = "productParticipant";
    public static final String POINT = "pointParticipant";

    @Bean(initMethod = "register", destroyMethod = "unregister")
    @DependsOn(JtaTransactionManagerConfig.USER_TRANSACTION_SERVICE)
    public RemoteXaParticipantRegistry remoteXaParticipantRegistry(
        RestClient.Builder builder,
        @Value("${services.product.url}") String productUrl,
        @Value("${services.point.url}") String pointUrl
    ) {
        return new RemoteXaParticipantRegistry(List.of(
            new XaParticipantClient(PRODUCT, builder.clone().baseUrl(productUrl).build()),
            new XaParticipantClient(POINT, builder.clone().baseUrl(pointUrl).build())
        ));
    }
}
