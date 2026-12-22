package com.example.common.lock;

import java.util.concurrent.TimeUnit;

/**
 * Redis 기반 분산 락.
 * 구현체는 distributed-lock.provider 설정으로 선택한다. (redisson | lettuce, 기본값 redisson)
 */
public interface RedisLockService {

    /**
     * 락 획득을 최대 waitTime 만큼 대기한다.
     *
     * @return 획득 성공 여부
     */
    boolean tryLock(String key, long waitTime, TimeUnit timeUnit) throws InterruptedException;

    /**
     * 현재 스레드가 보유한 락만 해제한다. (다른 스레드/인스턴스의 락은 지우지 않음)
     */
    void releaseLock(String key);
}
