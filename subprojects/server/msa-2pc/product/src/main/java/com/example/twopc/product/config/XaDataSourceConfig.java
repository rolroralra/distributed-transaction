package com.example.twopc.product.config;

import com.example.common.xa.participant.XaBranchExecutor;
import com.mysql.cj.jdbc.MysqlXADataSource;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XA 브랜치 전용 DataSource. 조회 / 스키마 생성은 Spring Boot 의 일반 DataSource(Hikari)가 담당하고,
 * 코디네이터의 Xid 로 여는 브랜치는 이 XADataSource 의 커넥션으로 수행한다. 두 DataSource 는 같은 DB 를 가리킨다.
 *
 * <p>XADataSource 를 Bean 으로 등록하면 Spring Boot 가 일반 DataSource 자동 설정을 끄므로 Bean 으로 노출하지 않는다.
 */
@Configuration(proxyBeanMethods = false)
public class XaDataSourceConfig {

    @Bean
    public XaBranchExecutor xaBranchExecutor(DataSourceProperties properties) {
        MysqlXADataSource xaDataSource = new MysqlXADataSource();
        xaDataSource.setUrl(properties.determineUrl());
        xaDataSource.setUser(properties.determineUsername());
        xaDataSource.setPassword(properties.determinePassword());
        return new XaBranchExecutor(xaDataSource);
    }
}
