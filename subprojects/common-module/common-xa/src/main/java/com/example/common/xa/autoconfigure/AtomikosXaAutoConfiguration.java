package com.example.common.xa.autoconfigure;

import com.atomikos.icatch.config.UserTransactionService;
import com.atomikos.icatch.config.UserTransactionServiceImp;
import com.atomikos.icatch.jta.UserTransactionManager;
import com.atomikos.jdbc.AtomikosDataSourceBean;
import com.example.common.xa.coordinator.XaParticipantRegistry;
import com.example.common.xa.coordinator.atomikos.AtomikosXaParticipantRecovery;
import java.util.Properties;
import javax.sql.DataSource;
import javax.sql.XADataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.jta.JtaTransactionManager;

/**
 * Atomikos 를 XA 코디네이터의 트랜잭션 매니저로 구성한다.
 * {@code twopc.xa.coordinator.enabled=true} 이고 Atomikos 가 클래스패스에 있을 때 동작한다.
 *
 * <ul>
 *   <li>Atomikos 코어 서비스({@link UserTransactionService}), {@link UserTransactionManager}, Spring {@link JtaTransactionManager}</li>
 *   <li>코디네이터 자신의 DB 용 {@link AtomikosDataSourceBean} ({@code spring.datasource.*} 사용)</li>
 *   <li>HTTP 참여자를 복구 가능한 리소스로 등록 ({@link AtomikosXaParticipantRecovery})</li>
 * </ul>
 *
 * <p>Atomikos 공식 starter(transactions-spring-boot3 6.0.0)는 Spring Boot 3.4+ 에서 {@code NoSuchMethodError} 가 나므로
 * starter 가 하던 구성을 여기서 한다. 모든 Bean 은 직접 정의하면 그것이 우선한다.
 *
 * <p>Atomikos 코어 서비스가 다른 Bean 보다 먼저 기동되도록 의존하는 Bean 은 {@link UserTransactionService} 를 주입받는다.
 */
@AutoConfiguration(
    before = XaCoordinatorAutoConfiguration.class,
    beforeName = {
        "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
        "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
        "org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration",
        "org.springframework.boot.autoconfigure.transaction.jta.JtaAutoConfiguration"
    })
@ConditionalOnClass(name = {"com.atomikos.icatch.config.UserTransactionServiceImp", "jakarta.transaction.TransactionManager"})
@ConditionalOnProperty(prefix = "twopc.xa.coordinator", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(XaAtomikosProperties.class)
public class AtomikosXaAutoConfiguration {

    private static final String MYSQL_XA_DATA_SOURCE = "com.mysql.cj.jdbc.MysqlXADataSource";

    @Bean(initMethod = "init", destroyMethod = "shutdownWait")
    @ConditionalOnMissingBean
    public UserTransactionService atomikosUserTransactionService(XaAtomikosProperties properties) {
        Properties atomikos = new Properties();
        atomikos.setProperty("com.atomikos.icatch.tm_unique_name", properties.transactionManagerUniqueName());
        atomikos.setProperty("com.atomikos.icatch.log_base_dir", properties.logBaseDir());
        atomikos.setProperty("com.atomikos.icatch.default_jta_timeout",
            String.valueOf(properties.defaultJtaTimeout().toMillis()));
        atomikos.setProperty("com.atomikos.icatch.max_timeout", String.valueOf(properties.maxTimeout().toMillis()));
        return new UserTransactionServiceImp(atomikos);
    }

    @Bean(initMethod = "init", destroyMethod = "close")
    @ConditionalOnMissingBean
    public UserTransactionManager atomikosTransactionManager(UserTransactionService userTransactionService) {
        UserTransactionManager transactionManager = new UserTransactionManager();
        // 코어 서비스는 userTransactionService Bean 이 시작 / 종료한다.
        transactionManager.setStartupTransactionService(false);
        transactionManager.setForceShutdown(false);
        return transactionManager;
    }

    @Bean
    @ConditionalOnMissingBean(TransactionManager.class)
    public JtaTransactionManager transactionManager(UserTransactionManager atomikosTransactionManager) {
        return new JtaTransactionManager(atomikosTransactionManager, atomikosTransactionManager);
    }

    @Bean(initMethod = "register", destroyMethod = "unregister")
    @ConditionalOnMissingBean
    public AtomikosXaParticipantRecovery atomikosXaParticipantRecovery(
        UserTransactionService userTransactionService,
        XaParticipantRegistry registry
    ) {
        return new AtomikosXaParticipantRecovery(registry);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.atomikos.jdbc.AtomikosDataSourceBean")
    @ConditionalOnProperty(prefix = "twopc.xa.atomikos.datasource", name = "enabled", havingValue = "true",
        matchIfMissing = true)
    @EnableConfigurationProperties(DataSourceProperties.class)
    static class AtomikosDataSourceConfiguration {

        /**
         * JTA 트랜잭션 안에서 얻은 커넥션은 Atomikos 가 브랜치로 enlist 한다. JtaTransactionManager Bean 이 있으므로
         * Spring Boot JPA 자동 설정이 이 DataSource 로 JTA 모드의 EntityManagerFactory 를 만든다.
         */
        @Bean(initMethod = "init", destroyMethod = "close")
        @ConditionalOnMissingBean({DataSource.class, XADataSource.class})
        AtomikosDataSourceBean dataSource(
            DataSourceProperties dataSourceProperties,
            XaAtomikosProperties properties,
            UserTransactionService userTransactionService
        ) {
            XaAtomikosProperties.DataSourceSettings settings = properties.datasource();
            String password = dataSourceProperties.determinePassword();

            Properties xaProperties = new Properties();
            xaProperties.setProperty("url", dataSourceProperties.determineUrl());
            xaProperties.setProperty("user", dataSourceProperties.determineUsername());
            xaProperties.setProperty("password", password == null ? "" : password);
            if (MYSQL_XA_DATA_SOURCE.equals(settings.xaDataSourceClassName())) {
                // XA 트랜잭션 동안 같은 물리 커넥션을 사용하도록 고정한다 (MySQL XA 권장 설정)
                xaProperties.setProperty("pinGlobalTxToPhysicalConnection", "true");
            }

            AtomikosDataSourceBean dataSource = new AtomikosDataSourceBean();
            dataSource.setUniqueResourceName(settings.uniqueResourceName());
            dataSource.setXaDataSourceClassName(settings.xaDataSourceClassName());
            dataSource.setXaProperties(xaProperties);
            dataSource.setMaxPoolSize(settings.maxPoolSize());
            return dataSource;
        }
    }
}
