package com.example.common.lock;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.common.lock.autoconfigure.DistributedLockAutoConfiguration;
import com.example.common.lock.impl.LettuceLockService;
import com.example.common.lock.impl.RedissonLockService;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class RedisLockServiceIntegrationTest {

    private static final String KEY = "lock:test";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Configuration
    @ImportAutoConfiguration({
            DistributedLockAutoConfiguration.class,
            org.redisson.spring.starter.RedissonAutoConfigurationV2.class,
            RedisAutoConfiguration.class
    })
    static class TestConfig {
    }

    abstract static class Contract {

        @Autowired
        RedisLockService lockService;

        private final ExecutorService otherThread = Executors.newSingleThreadExecutor();

        @AfterEach
        void tearDown() {
            lockService.releaseLock(KEY);
            otherThread.shutdownNow();
        }

        @Test
        void 다른_스레드가_보유한_락은_획득할_수_없다() throws Exception {
            assertThat(lockService.tryLock(KEY, 1, TimeUnit.SECONDS)).isTrue();

            assertThat(tryLockInOtherThread(200)).isFalse();
        }

        @Test
        void 소유자가_아닌_스레드는_락을_해제할_수_없다() throws Exception {
            assertThat(lockService.tryLock(KEY, 1, TimeUnit.SECONDS)).isTrue();

            CompletableFuture.runAsync(() -> lockService.releaseLock(KEY), otherThread).get();

            assertThat(tryLockInOtherThread(200)).isFalse();
        }

        @Test
        void 대기_중_락이_해제되면_획득한다() throws Exception {
            assertThat(lockService.tryLock(KEY, 1, TimeUnit.SECONDS)).isTrue();

            CompletableFuture<Boolean> waiting = CompletableFuture.supplyAsync(() -> {
                try {
                    boolean acquired = lockService.tryLock(KEY, 3, TimeUnit.SECONDS);
                    lockService.releaseLock(KEY);
                    return acquired;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }, otherThread);

            Thread.sleep(300);
            lockService.releaseLock(KEY);

            assertThat(waiting.get(5, TimeUnit.SECONDS)).isTrue();
        }

        @Test
        void leaseTime_이_지나면_락이_만료되어_다른_스레드가_획득한다() throws Exception {
            assertThat(lockService.tryLock(KEY, 1_000, 300, TimeUnit.MILLISECONDS)).isTrue();

            Thread.sleep(600);

            boolean acquiredByOther = CompletableFuture.supplyAsync(() -> {
                try {
                    boolean acquired = lockService.tryLock(KEY, 200, TimeUnit.MILLISECONDS);
                    lockService.releaseLock(KEY);
                    return acquired;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }, otherThread).get(5, TimeUnit.SECONDS);

            assertThat(acquiredByOther).isTrue();
        }

        @Test
        void leaseTime_이전에는_다른_스레드가_획득할_수_없다() throws Exception {
            assertThat(lockService.tryLock(KEY, 1_000, 5_000, TimeUnit.MILLISECONDS)).isTrue();

            assertThat(tryLockInOtherThread(200)).isFalse();
        }

        private boolean tryLockInOtherThread(long waitMillis) throws Exception {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return lockService.tryLock(KEY, waitMillis, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }, otherThread).get(5, TimeUnit.SECONDS);
        }
    }

    @Nested
    @SpringBootTest(classes = TestConfig.class, properties = "distributed-lock.provider=redisson")
    class Redisson extends Contract {

        @Test
        void Redisson_구현체가_선택된다() {
            assertThat(lockService).isInstanceOf(RedissonLockService.class);
        }
    }

    @Nested
    @SpringBootTest(classes = TestConfig.class, properties = "distributed-lock.provider=lettuce")
    class Lettuce extends Contract {

        @Autowired
        RedisConnectionFactory connectionFactory;

        @Test
        void Lettuce_구현체와_LettuceConnectionFactory_가_선택된다() {
            assertThat(lockService).isInstanceOf(LettuceLockService.class);
            assertThat(connectionFactory).isInstanceOf(LettuceConnectionFactory.class);
        }
    }
}
