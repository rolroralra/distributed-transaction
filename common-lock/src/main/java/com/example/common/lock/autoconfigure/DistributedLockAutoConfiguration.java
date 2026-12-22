package com.example.common.lock.autoconfigure;

import com.example.common.lock.DistributedLockAspect;
import com.example.common.lock.RedisLockService;
import com.example.common.lock.impl.LettuceLockService;
import com.example.common.lock.impl.RedissonLockService;
import org.redisson.api.RedissonClient;
import org.redisson.spring.starter.RedissonAutoConfigurationV2;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * {@link com.example.common.lock.DistributedLock} 를 위한 자동 설정.
 *
 * <p>redisson-spring-boot-starter 는 RedisConnectionFactory 가 없으면 RedissonConnectionFactory 를 등록해서
 * StringRedisTemplate 까지 Redisson 으로 동작하게 만든다. RedisTemplate 계열이 Lettuce 를 쓰도록
 * Redisson / Redis 자동 설정보다 먼저 LettuceConnectionFactory 를 등록한다.
 *
 * <p>모든 빈은 {@link ConditionalOnMissingBean} 이므로 애플리케이션에서 직접 정의하면 그 빈이 우선한다.
 */
@AutoConfiguration(before = {RedissonAutoConfigurationV2.class, RedisAutoConfiguration.class})
@ConditionalOnProperty(
        prefix = DistributedLockProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties({DistributedLockProperties.class, RedisProperties.class})
public class DistributedLockAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RedisConnectionFactory.class)
    public LettuceConnectionFactory redisConnectionFactory(RedisProperties redisProperties) {
        RedisStandaloneConfiguration configuration =
                new RedisStandaloneConfiguration(redisProperties.getHost(), redisProperties.getPort());
        configuration.setDatabase(redisProperties.getDatabase());
        if (redisProperties.getUsername() != null) {
            configuration.setUsername(redisProperties.getUsername());
        }
        if (redisProperties.getPassword() != null) {
            configuration.setPassword(redisProperties.getPassword());
        }
        return new LettuceConnectionFactory(configuration);
    }

    @Bean
    @ConditionalOnMissingBean(RedisLockService.class)
    @ConditionalOnProperty(
            prefix = DistributedLockProperties.PREFIX, name = "provider", havingValue = "redisson", matchIfMissing = true)
    public RedissonLockService redissonLockService(RedissonClient redissonClient) {
        return new RedissonLockService(redissonClient);
    }

    @Bean
    @ConditionalOnMissingBean(RedisLockService.class)
    @ConditionalOnProperty(prefix = DistributedLockProperties.PREFIX, name = "provider", havingValue = "lettuce")
    public LettuceLockService lettuceLockService(
            StringRedisTemplate stringRedisTemplate, DistributedLockProperties properties) {
        DistributedLockProperties.Lettuce lettuce = properties.lettuce();
        return new LettuceLockService(stringRedisTemplate, lettuce.leaseTime(), lettuce.retryInterval());
    }

    @Bean
    @ConditionalOnMissingBean
    public DistributedLockAspect distributedLockAspect(RedisLockService redisLockService) {
        return new DistributedLockAspect(redisLockService);
    }
}
