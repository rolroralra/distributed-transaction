package com.example.common.lock.impl;

import com.example.common.lock.RedisLockService;
import java.util.concurrent.TimeUnit;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

/**
 * Redisson RLock 기반 구현.
 * - pub/sub 으로 락 해제를 통지받아 대기하므로 polling 부하가 없다.
 * - leaseTime 을 지정하지 않으면 watchdog 이 작업이 끝날 때까지 TTL 을 자동 연장하고,
 *   지정하면 watchdog 없이 leaseTime 후 만료된다.
 * - 같은 스레드의 재진입을 지원한다.
 */
public class RedissonLockService implements RedisLockService {

    private final RedissonClient redissonClient;

    public RedissonLockService(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public boolean tryLock(String key, long waitTime, long leaseTime, TimeUnit timeUnit)
            throws InterruptedException {
        RLock lock = redissonClient.getLock(key);
        if (leaseTime == DEFAULT_LEASE_TIME) {
            return lock.tryLock(waitTime, timeUnit);
        }
        return lock.tryLock(waitTime, leaseTime, timeUnit);
    }

    @Override
    public void releaseLock(String key) {
        RLock lock = redissonClient.getLock(key);
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
