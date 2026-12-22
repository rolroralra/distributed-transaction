package com.example.common.lock;

import java.util.concurrent.TimeUnit;

/**
 * Redis 기반 분산 락.
 * 구현체는 distributed-lock.provider 설정으로 선택한다. (redisson | lettuce, 기본값 redisson)
 */
public interface RedisLockService {

    /** leaseTime 을 지정하지 않음. 구현체 기본 동작(Redisson watchdog / Lettuce 설정값)을 따른다. */
    long DEFAULT_LEASE_TIME = -1L;

    /**
     * 락 획득을 최대 waitTime 만큼 대기한다. leaseTime 은 구현체 기본값을 따른다.
     *
     * @return 획득 성공 여부
     */
    default boolean tryLock(String key, long waitTime, TimeUnit timeUnit) throws InterruptedException {
        return tryLock(key, waitTime, DEFAULT_LEASE_TIME, timeUnit);
    }

    /**
     * 락 획득을 최대 waitTime 만큼 대기하고, 획득한 락은 leaseTime 이 지나면 자동 만료된다.
     *
     * @param leaseTime 락 보유 최대 시간. {@link #DEFAULT_LEASE_TIME} 이면 구현체 기본 동작
     * @return 획득 성공 여부
     */
    boolean tryLock(String key, long waitTime, long leaseTime, TimeUnit timeUnit) throws InterruptedException;

    /**
     * 현재 스레드가 보유한 락만 해제한다. (다른 스레드/인스턴스의 락은 지우지 않음)
     */
    void releaseLock(String key);
}
