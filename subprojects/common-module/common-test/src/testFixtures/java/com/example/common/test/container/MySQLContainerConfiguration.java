package com.example.common.test.container;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * MySQL 컨테이너를 띄우고 {@code spring.datasource.*} 프로퍼티를 등록한다.
 *
 * <p>컨테이너 수명 정책은 {@link RedisContainerConfiguration} 과 같다(JVM 당 singleton).
 * MySQL readiness 확인에 JDBC 드라이버가 필요하므로, 사용하는 모듈의 test runtime classpath 에
 * {@code com.mysql:mysql-connector-j} 가 있어야 한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MySQLContainerConfiguration {

    public static final DockerImageName IMAGE = DockerImageName.parse("mysql:8.0");
    public static final String DATABASE_NAME = "commerce_example";
    public static final String USERNAME = "root";
    public static final String PASSWORD = "test";

    @Bean
    DynamicPropertyRegistrar mysqlContainerProperties() {
        MySQLContainer<?> mysql = Holder.CONTAINER;
        return registry -> {
            registry.add("spring.datasource.url", mysql::getJdbcUrl);
            registry.add("spring.datasource.username", mysql::getUsername);
            registry.add("spring.datasource.password", mysql::getPassword);
        };
    }

    /** 처음 접근할 때 컨테이너를 기동하는 lazy holder. */
    private static final class Holder {

        private static final MySQLContainer<?> CONTAINER = start();

        private static MySQLContainer<?> start() {
            MySQLContainer<?> container = new MySQLContainer<>(IMAGE)
                .withDatabaseName(DATABASE_NAME)
                .withUsername(USERNAME)
                .withPassword(PASSWORD);
            container.start();
            return container;
        }
    }
}
