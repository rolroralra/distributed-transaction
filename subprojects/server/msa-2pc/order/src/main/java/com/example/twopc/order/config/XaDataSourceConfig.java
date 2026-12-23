package com.example.twopc.order.config;

import com.atomikos.jdbc.AtomikosDataSourceBean;
import java.util.Properties;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;

/**
 * order DB 의 XA DataSource. JTA 트랜잭션 안에서 얻은 커넥션은 Atomikos 가 브랜치로 enlist 한다.
 *
 * <p>JtaTransactionManager Bean 이 있으므로 Spring Boot JPA 자동 설정이 이 DataSource 로 JTA 모드의
 * EntityManagerFactory 를 만든다.
 */
@Configuration(proxyBeanMethods = false)
public class XaDataSourceConfig {

    private static final String MYSQL_XA_DATASOURCE = "com.mysql.cj.jdbc.MysqlXADataSource";

    @Bean(initMethod = "init", destroyMethod = "close")
    @DependsOn(JtaTransactionManagerConfig.USER_TRANSACTION_SERVICE)
    public AtomikosDataSourceBean dataSource(DataSourceProperties properties) {
        Properties xaProperties = new Properties();
        xaProperties.setProperty("url", properties.determineUrl());
        xaProperties.setProperty("user", properties.determineUsername());
        xaProperties.setProperty("password", properties.determinePassword() == null ? "" : properties.determinePassword());
        // XA 트랜잭션 동안 같은 물리 커넥션을 사용하도록 고정한다 (MySQL XA 권장 설정)
        xaProperties.setProperty("pinGlobalTxToPhysicalConnection", "true");

        AtomikosDataSourceBean dataSource = new AtomikosDataSourceBean();
        dataSource.setUniqueResourceName("orderXaDataSource");
        dataSource.setXaDataSourceClassName(MYSQL_XA_DATASOURCE);
        dataSource.setXaProperties(xaProperties);
        dataSource.setMaxPoolSize(10);
        return dataSource;
    }
}
