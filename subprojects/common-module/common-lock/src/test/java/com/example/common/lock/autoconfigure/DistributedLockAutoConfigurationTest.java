package com.example.common.lock.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.example.common.lock.DistributedLockAspect;
import com.example.common.lock.RedisLockService;
import com.example.common.lock.impl.LettuceLockService;
import com.example.common.lock.impl.RedissonLockService;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.redisson.spring.starter.RedissonAutoConfigurationV2;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * Redis 연결 없이 자동 설정의 빈 등록 조건만 검증한다.
 * RedissonClient 는 생성 시 Redis 에 접속하므로 mock 으로 대체한다.
 */
class DistributedLockAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    DistributedLockAutoConfiguration.class,
                    RedissonAutoConfigurationV2.class,
                    RedisAutoConfiguration.class))
            .withBean(RedissonClient.class, () -> mock(RedissonClient.class));

    @Test
    void 기본설정이면_Redisson_구현체와_Aspect_를_등록한다() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(RedisLockService.class);
            assertThat(context).getBean(RedisLockService.class).isInstanceOf(RedissonLockService.class);
            assertThat(context).hasSingleBean(DistributedLockAspect.class);

            DistributedLockProperties properties = context.getBean(DistributedLockProperties.class);
            assertThat(properties.enabled()).isTrue();
            assertThat(properties.provider()).isEqualTo(DistributedLockProperties.Provider.REDISSON);
            assertThat(properties.lettuce().leaseTime()).isEqualTo(Duration.ofSeconds(30));
            assertThat(properties.lettuce().retryInterval()).isEqualTo(Duration.ofMillis(50));
        });
    }

    @Test
    void Redisson_자동설정보다_먼저_LettuceConnectionFactory_를_등록한다() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(RedisConnectionFactory.class);
            assertThat(context).getBean(RedisConnectionFactory.class).isInstanceOf(LettuceConnectionFactory.class);
        });
    }

    @Test
    void provider_가_lettuce_면_Lettuce_구현체를_등록한다() {
        contextRunner
                .withPropertyValues(
                        "distributed-lock.provider=lettuce",
                        "distributed-lock.lettuce.lease-time=10s",
                        "distributed-lock.lettuce.retry-interval=100ms")
                .run(context -> {
                    assertThat(context).getBean(RedisLockService.class).isInstanceOf(LettuceLockService.class);

                    DistributedLockProperties.Lettuce lettuce =
                            context.getBean(DistributedLockProperties.class).lettuce();
                    assertThat(lettuce.leaseTime()).isEqualTo(Duration.ofSeconds(10));
                    assertThat(lettuce.retryInterval()).isEqualTo(Duration.ofMillis(100));
                });
    }

    @Test
    void enabled_가_false_면_락_관련_빈을_등록하지_않는다() {
        contextRunner
                .withPropertyValues("distributed-lock.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(RedisLockService.class);
                    assertThat(context).doesNotHaveBean(DistributedLockAspect.class);
                    assertThat(context).doesNotHaveBean(DistributedLockProperties.class);
                });
    }

    @Test
    void 사용자가_정의한_RedisLockService_가_있으면_그것을_사용한다() {
        RedisLockService custom = new NoopLockService();

        contextRunner
                .withBean("customLockService", RedisLockService.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasSingleBean(RedisLockService.class);
                    assertThat(context.getBean(RedisLockService.class)).isSameAs(custom);
                    assertThat(context).hasSingleBean(DistributedLockAspect.class);
                });
    }

    @Test
    void lease_time_이_0_이하면_컨텍스트_기동에_실패한다() {
        contextRunner
                .withPropertyValues("distributed-lock.provider=lettuce", "distributed-lock.lettuce.lease-time=0s")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("distributed-lock.lettuce.lease-time"));
    }

    private static final class NoopLockService implements RedisLockService {

        @Override
        public boolean tryLock(String key, long waitTime, long leaseTime, TimeUnit timeUnit) {
            return true;
        }

        @Override
        public void releaseLock(String key) {
        }
    }
}
