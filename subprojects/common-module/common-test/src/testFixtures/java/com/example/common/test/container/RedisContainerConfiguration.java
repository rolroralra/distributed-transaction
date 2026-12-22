package com.example.common.test.container;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Redis 컨테이너를 띄우고 {@code spring.data.redis.*} 프로퍼티를 등록한다.
 *
 * <p>컨테이너는 JVM 당 한 번만 기동되는 singleton 이며(종료는 Testcontainers Ryuk 가 담당),
 * 서로 다른 Spring context 사이에서도 같은 컨테이너를 공유한다. 컨테이너를 Spring Bean 으로 등록하지 않는 이유는
 * 한 context 가 닫힐 때 다른 context 가 쓰는 컨테이너까지 함께 종료되는 것을 막기 위해서다.
 *
 * <p>Redisson starter 가 {@code spring.data.redis.*} 를 직접 읽으므로 {@code @ServiceConnection} 대신
 * {@link DynamicPropertyRegistrar} 로 프로퍼티를 주입한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RedisContainerConfiguration {

    public static final DockerImageName IMAGE = DockerImageName.parse("redis:7-alpine");
    public static final int PORT = 6379;

    @Bean
    DynamicPropertyRegistrar redisContainerProperties() {
        GenericContainer<?> redis = Holder.CONTAINER;
        return registry -> {
            registry.add("spring.data.redis.host", redis::getHost);
            registry.add("spring.data.redis.port", () -> redis.getMappedPort(PORT));
        };
    }

    /** 처음 접근할 때 컨테이너를 기동하는 lazy holder. */
    private static final class Holder {

        private static final GenericContainer<?> CONTAINER = start();

        private static GenericContainer<?> start() {
            GenericContainer<?> container = new GenericContainer<>(IMAGE).withExposedPorts(PORT);
            container.start();
            return container;
        }
    }
}
