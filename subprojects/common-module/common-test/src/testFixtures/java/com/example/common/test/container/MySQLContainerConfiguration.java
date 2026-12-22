package com.example.common.test.container;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportAware;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.util.Assert;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * MySQL 컨테이너를 띄우고 {@code spring.datasource.*} 프로퍼티를 등록한다.
 *
 * <p>{@link EnableMySQLContainer} 의 속성(image, databaseName, username, password)을 {@link ImportAware} 로 읽어
 * 컨테이너를 구성한다. 컨테이너 수명 정책은 {@link RedisContainerConfiguration} 과 같다(속성 조합마다 JVM 당 singleton).
 * MySQL readiness 확인에 JDBC 드라이버가 필요하므로, 사용하는 모듈의 test runtime classpath 에
 * {@code com.mysql:mysql-connector-j} 가 있어야 한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MySQLContainerConfiguration implements ImportAware {

    public static final String DEFAULT_IMAGE = "mysql:8.0";
    public static final String DEFAULT_DATABASE_NAME = "commerce_example";
    public static final String DEFAULT_USERNAME = "root";
    public static final String DEFAULT_PASSWORD = "test";

    private static final Map<Spec, MySQLContainer<?>> CONTAINERS = new ConcurrentHashMap<>();

    private Spec spec = Spec.from(MergedAnnotation.of(EnableMySQLContainer.class).synthesize());

    @Override
    public void setImportMetadata(AnnotationMetadata importMetadata) {
        MergedAnnotation<EnableMySQLContainer> annotation =
            importMetadata.getAnnotations().get(EnableMySQLContainer.class);
        if (annotation.isPresent()) {
            this.spec = Spec.from(annotation.synthesize());
        }
    }

    @Bean
    DynamicPropertyRegistrar mysqlContainerProperties() {
        MySQLContainer<?> mysql = CONTAINERS.computeIfAbsent(spec, Spec::start);
        return registry -> {
            registry.add("spring.datasource.url", mysql::getJdbcUrl);
            registry.add("spring.datasource.username", mysql::getUsername);
            registry.add("spring.datasource.password", mysql::getPassword);
        };
    }

    /** 컨테이너를 구분하는 키. 같은 Spec 이면 같은 컨테이너를 재사용한다. */
    record Spec(String image, String databaseName, String username, String password) {

        Spec {
            Assert.hasText(image, "@EnableMySQLContainer.image must not be blank");
            Assert.hasText(databaseName, "@EnableMySQLContainer.databaseName must not be blank");
            Assert.hasText(username, "@EnableMySQLContainer.username must not be blank");
        }

        static Spec from(EnableMySQLContainer annotation) {
            return new Spec(annotation.image(), annotation.databaseName(), annotation.username(),
                annotation.password());
        }

        MySQLContainer<?> start() {
            // 공식 mysql 이미지가 아닌 경우(예: 사내 레지스트리 미러)도 MySQLContainer 로 다룰 수 있도록 호환 선언
            DockerImageName imageName = DockerImageName.parse(image).asCompatibleSubstituteFor("mysql");
            MySQLContainer<?> container = new MySQLContainer<>(imageName)
                .withDatabaseName(databaseName)
                .withUsername(username)
                .withPassword(password);
            container.start();
            return container;
        }
    }
}
