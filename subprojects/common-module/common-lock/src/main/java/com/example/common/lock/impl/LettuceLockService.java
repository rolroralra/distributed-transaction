package com.example.common.lock.impl;

import com.example.common.lock.RedisLockService;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * Lettuce(StringRedisTemplate) 기반 SET NX + spin lock 구현.
 * - 값에 "인스턴스ID:스레드ID" 토큰을 저장하고, 해제 시 Lua 스크립트로 토큰이 같을 때만 삭제한다.
 * - leaseTime(미지정 시 설정값 기본 leaseTime)으로 TTL 을 걸며 자동 연장(watchdog)은 하지 않는다.
 *   작업이 leaseTime 보다 오래 걸리면 락이 먼저 풀릴 수 있다.
 * - 재진입을 지원하지 않는다.
 */
public class LettuceLockService implements RedisLockService {

    private static final RedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private final String instanceId = UUID.randomUUID().toString();
    private final StringRedisTemplate stringRedisTemplate;
    private final Duration defaultLeaseTime;
    private final Duration retryInterval;

    public LettuceLockService(
            StringRedisTemplate stringRedisTemplate,
            Duration defaultLeaseTime,
            Duration retryInterval
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.defaultLeaseTime = defaultLeaseTime;
        this.retryInterval = retryInterval;
    }

    @Override
    public boolean tryLock(String key, long waitTime, long leaseTime, TimeUnit timeUnit)
            throws InterruptedException {
        String token = ownerToken();
        Duration ttl = resolveLeaseTime(leaseTime, timeUnit);
        long deadline = System.nanoTime() + timeUnit.toNanos(waitTime);

        while (true) {
            if (acquire(key, token, ttl)) {
                return true;
            }
            if (System.nanoTime() >= deadline) {
                return false;
            }
            Thread.sleep(retryInterval.toMillis());
        }
    }

    @Override
    public void releaseLock(String key) {
        stringRedisTemplate.execute(RELEASE_SCRIPT, List.of(key), ownerToken());
    }

    private Duration resolveLeaseTime(long leaseTime, TimeUnit timeUnit) {
        if (leaseTime == DEFAULT_LEASE_TIME) {
            return defaultLeaseTime;
        }
        return Duration.of(leaseTime, timeUnit.toChronoUnit());
    }

    private boolean acquire(String key, String token, Duration ttl) {
        return Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(key, token, ttl));
    }

    private String ownerToken() {
        return instanceId + ":" + Thread.currentThread().getId();
    }
}
