package com.example.common.lock.autoconfigure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 분산 락 설정.
 *
 * <pre>{@code
 * distributed-lock:
 *   enabled: true          # false 면 락 관련 빈을 등록하지 않는다
 *   provider: redisson     # redisson | lettuce
 *   lettuce:
 *     lease-time: 30s      # 락 TTL (자동 연장 없음)
 *     retry-interval: 50ms # 락 재시도 간격
 * }</pre>
 */
@ConfigurationProperties(prefix = DistributedLockProperties.PREFIX)
public record DistributedLockProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("redisson") Provider provider,
        @DefaultValue Lettuce lettuce
) {

    public static final String PREFIX = "distributed-lock";

    public enum Provider {
        REDISSON, LETTUCE
    }

    public record Lettuce(
            @DefaultValue("30s") Duration leaseTime,
            @DefaultValue("50ms") Duration retryInterval
    ) {

        public Lettuce {
            requirePositive("lease-time", leaseTime);
            requirePositive("retry-interval", retryInterval);
        }

        private static void requirePositive(String name, Duration value) {
            if (value == null || value.isZero() || value.isNegative()) {
                throw new IllegalArgumentException(
                        PREFIX + ".lettuce." + name + " 는 0보다 커야 합니다. value=" + value);
            }
        }
    }
}
