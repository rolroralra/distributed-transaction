package com.example.twopc.order.config;

import com.atomikos.icatch.config.UserTransactionService;
import com.atomikos.icatch.config.UserTransactionServiceImp;
import com.atomikos.icatch.jta.UserTransactionManager;
import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.transaction.jta.JtaTransactionManager;

/**
 * Atomikos 를 트랜잭션 코디네이터로 사용하는 Spring {@link JtaTransactionManager}.
 *
 * <p>Atomikos starter(transactions-spring-boot3 6.0.0)는 Spring Boot 3.3 이하의
 * {@code TransactionManagerCustomizers.customize(PlatformTransactionManager)} 를 호출해서 Boot 3.4+ 에서
 * {@code NoSuchMethodError} 가 발생하므로, starter 가 하던 구성을 직접 한다.
 */
@Configuration(proxyBeanMethods = false)
public class JtaTransactionManagerConfig {

    static final String USER_TRANSACTION_SERVICE = "userTransactionService";

    /**
     * Atomikos 코어 서비스. 트랜잭션 로그와 복구(recovery)를 담당하므로 XA DataSource 보다 먼저 기동되어야 한다.
     */
    @Bean(name = USER_TRANSACTION_SERVICE, initMethod = "init", destroyMethod = "shutdownWait")
    public UserTransactionService userTransactionService(AtomikosProperties properties) {
        Properties atomikos = new Properties();
        atomikos.setProperty("com.atomikos.icatch.tm_unique_name", properties.transactionManagerUniqueName());
        atomikos.setProperty("com.atomikos.icatch.log_base_dir", properties.logBaseDir());
        atomikos.setProperty("com.atomikos.icatch.default_jta_timeout",
            String.valueOf(properties.defaultJtaTimeout().toMillis()));
        atomikos.setProperty("com.atomikos.icatch.max_timeout", String.valueOf(properties.maxTimeout().toMillis()));
        return new UserTransactionServiceImp(atomikos);
    }

    @Bean(initMethod = "init", destroyMethod = "close")
    @DependsOn(USER_TRANSACTION_SERVICE)
    public UserTransactionManager atomikosTransactionManager() {
        UserTransactionManager transactionManager = new UserTransactionManager();
        // userTransactionService Bean 이 이미 기동했으므로 여기서 다시 시작/종료하지 않는다.
        transactionManager.setStartupTransactionService(false);
        transactionManager.setForceShutdown(false);
        return transactionManager;
    }

    @Bean
    public JtaTransactionManager transactionManager(UserTransactionManager atomikosTransactionManager) {
        return new JtaTransactionManager(atomikosTransactionManager, atomikosTransactionManager);
    }
}
