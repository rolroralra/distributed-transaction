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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Redis 컨테이너를 띄우고 {@code spring.data.redis.*} 프로퍼티를 등록한다.
 *
 * <p>{@link EnableRedisContainer} 의 속성(image, password)을 {@link ImportAware} 로 읽어 컨테이너를 구성한다.
 * 컨테이너는 속성 조합({@link Spec})마다 JVM 당 한 번만 기동되며(종료는 Testcontainers Ryuk 가 담당),
 * 같은 조합을 쓰는 서로 다른 Spring context 는 같은 컨테이너를 공유한다. 컨테이너를 Spring Bean 으로 등록하지 않는 이유는
 * 한 context 가 닫힐 때 다른 context 가 쓰는 컨테이너까지 함께 종료되는 것을 막기 위해서다.
 *
 * <p>Redisson starter 가 {@code spring.data.redis.*} 를 직접 읽으므로 {@code @ServiceConnection} 대신
 * {@link DynamicPropertyRegistrar} 로 프로퍼티를 주입한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RedisContainerConfiguration implements ImportAware {

    public static final String DEFAULT_IMAGE = "redis:7-alpine";
    public static final int PORT = 6379;

    private static final Map<Spec, GenericContainer<?>> CONTAINERS = new ConcurrentHashMap<>();

    private Spec spec = Spec.from(MergedAnnotation.of(EnableRedisContainer.class).synthesize());

    @Override
    public void setImportMetadata(AnnotationMetadata importMetadata) {
        MergedAnnotation<EnableRedisContainer> annotation =
            importMetadata.getAnnotations().get(EnableRedisContainer.class);
        if (annotation.isPresent()) {
            this.spec = Spec.from(annotation.synthesize());
        }
    }

    @Bean
    DynamicPropertyRegistrar redisContainerProperties() {
        Spec current = spec;
        GenericContainer<?> redis = CONTAINERS.computeIfAbsent(current, Spec::start);
        return registry -> {
            registry.add("spring.data.redis.host", redis::getHost);
            registry.add("spring.data.redis.port", () -> redis.getMappedPort(PORT));
            if (current.hasPassword()) {
                registry.add("spring.data.redis.password", current::password);
            }
        };
    }

    /** 컨테이너를 구분하는 키. 같은 Spec 이면 같은 컨테이너를 재사용한다. */
    record Spec(String image, String password) {

        Spec {
            Assert.hasText(image, "@EnableRedisContainer.image must not be blank");
        }

        static Spec from(EnableRedisContainer annotation) {
            return new Spec(annotation.image(), annotation.password());
        }

        boolean hasPassword() {
            return !password.isEmpty();
        }

        GenericContainer<?> start() {
            GenericContainer<?> container = new GenericContainer<>(DockerImageName.parse(image))
                .withExposedPorts(PORT);
            if (hasPassword()) {
                container = container.withCommand("redis-server", "--requirepass", password);
            }
            container.start();
            return container;
        }
    }
}
