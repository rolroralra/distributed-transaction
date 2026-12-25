package com.example.common.xa.autoconfigure;

import com.example.common.xa.participant.XaBranchExecutor;
import com.example.common.xa.participant.XaParticipantController;
import com.example.common.xa.participant.XaParticipantExceptionHandler;
import com.mysql.cj.jdbc.MysqlXADataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XA 참여자 자동 설정. {@code twopc.xa.participant.enabled=true} 일 때 동작한다.
 *
 * <ul>
 *   <li>{@link XaBranchExecutor}: MySQL 드라이버가 있으면 {@code spring.datasource.*} 값으로 XADataSource 를 만들어 생성한다.
 *       직접 Bean 을 정의하면 그것을 쓴다.</li>
 *   <li>{@code /xa/commit}, {@code /xa/rollback}, {@code /xa/recover} API 와 예외 핸들러</li>
 * </ul>
 *
 * <p>XADataSource 는 Bean 으로 노출하지 않는다. 노출하면 Spring Boot 가 일반 DataSource(Hikari) 자동 설정을 끈다.
 */
@AutoConfiguration(afterName = "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "twopc.xa.participant", name = "enabled", havingValue = "true")
public class XaParticipantAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public XaParticipantController xaParticipantController(XaBranchExecutor xaBranchExecutor) {
        return new XaParticipantController(xaBranchExecutor);
    }

    @Bean
    @ConditionalOnMissingBean
    public XaParticipantExceptionHandler xaParticipantExceptionHandler() {
        return new XaParticipantExceptionHandler();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.mysql.cj.jdbc.MysqlXADataSource")
    @EnableConfigurationProperties(DataSourceProperties.class)
    static class MySqlXaBranchExecutorConfiguration {

        @Bean
        @ConditionalOnMissingBean
        XaBranchExecutor xaBranchExecutor(DataSourceProperties properties) {
            MysqlXADataSource xaDataSource = new MysqlXADataSource();
            xaDataSource.setUrl(properties.determineUrl());
            xaDataSource.setUser(properties.determineUsername());
            xaDataSource.setPassword(properties.determinePassword());
            return new XaBranchExecutor(xaDataSource);
        }
    }
}
