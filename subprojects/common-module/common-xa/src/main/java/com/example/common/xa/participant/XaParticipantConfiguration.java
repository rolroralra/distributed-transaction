package com.example.common.xa.participant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XA 참여자의 2단계 / 복구 API 구성. 사용하는 서비스는 {@link XaBranchExecutor} Bean 을 등록하고 이 설정을 {@code @Import} 한다.
 *
 * <p>{@code XADataSource} 를 Bean 으로 등록하면 Spring Boot 가 일반 DataSource(Hikari) 자동 설정을 끄므로,
 * XADataSource 는 Bean 으로 노출하지 말고 {@link XaBranchExecutor} 생성자에 직접 넘긴다.
 */
@Configuration(proxyBeanMethods = false)
public class XaParticipantConfiguration {

    @Bean
    public XaParticipantController xaParticipantController(XaBranchExecutor xaBranchExecutor) {
        return new XaParticipantController(xaBranchExecutor);
    }

    @Bean
    public XaParticipantExceptionHandler xaParticipantExceptionHandler() {
        return new XaParticipantExceptionHandler();
    }
}
