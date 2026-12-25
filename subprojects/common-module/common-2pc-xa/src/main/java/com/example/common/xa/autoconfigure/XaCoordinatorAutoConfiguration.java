package com.example.common.xa.autoconfigure;

import com.example.common.xa.coordinator.XaParticipantClient;
import com.example.common.xa.coordinator.XaParticipantRegistry;
import com.example.common.xa.coordinator.XaParticipants;
import jakarta.transaction.TransactionManager;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * XA 코디네이터 자동 설정. {@code twopc.xa.coordinator.enabled=true} 일 때 동작한다. 트랜잭션 매니저에 의존하지 않는다.
 *
 * <ul>
 *   <li>{@link XaParticipantRegistry}: {@code twopc.xa.coordinator.participants} 로 참여자별 클라이언트를 만든다.
 *       HTTP 타임아웃 등은 Spring Boot 의 {@code RestClient.Builder} 설정({@code spring.http.client.*})을 따른다.</li>
 *   <li>{@link XaParticipants}: JTA {@link TransactionManager} Bean 이 필요하다. Atomikos 를 쓰면
 *       {@link AtomikosXaAutoConfiguration} 이 만들어 준다.</li>
 * </ul>
 */
@AutoConfiguration(afterName = "org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration")
@ConditionalOnClass(name = "jakarta.transaction.TransactionManager")
@ConditionalOnProperty(prefix = "twopc.xa.coordinator", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(XaCoordinatorProperties.class)
public class XaCoordinatorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public XaParticipantRegistry xaParticipantRegistry(
        XaCoordinatorProperties properties,
        ObjectProvider<RestClient.Builder> restClientBuilder
    ) {
        RestClient.Builder builder = restClientBuilder.getIfAvailable(RestClient::builder);
        List<XaParticipantClient> clients = properties.participants().entrySet().stream()
            .map(entry -> new XaParticipantClient(
                entry.getKey(),
                builder.clone().baseUrl(entry.getValue().url().toString()).build()))
            .toList();
        return new XaParticipantRegistry(clients);
    }

    @Bean
    @ConditionalOnMissingBean
    public XaParticipants xaParticipants(TransactionManager transactionManager, XaParticipantRegistry registry) {
        return new XaParticipants(transactionManager, registry);
    }
}
