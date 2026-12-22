package com.example.common.lock;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * 메서드 실행 전후로 Redis 분산 락을 획득/해제한다.
 *
 * <pre>{@code
 * @DistributedLock(key = "'order:monolithic:' + #request.orderId()")
 * public void placeOrder(PlaceOrderRequest request) { ... }}</pre>
 *
 *
 * <pre>{@code
 * // 최대 3초 대기, 획득 후 10초가 지나면 락 자동 만료
 * @DistributedLock(key = "'order:' + #request.orderId()", waitTime = 3, leaseTime = 10)
 * }</pre>
 * &#64;
 * </pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DistributedLock {

    /** 락 키. 메서드 파라미터를 참조하는 SpEL 식 (예: "'order:' + #request.orderId()"). */
    String key();

    /** 락 획득 최대 대기 시간. */
    long waitTime() default 3L;

    /**
     * 락 보유 최대 시간. 이 시간이 지나면 메서드가 끝나지 않았어도 락이 만료된다.
     * 기본값 {@link RedisLockService#DEFAULT_LEASE_TIME}(-1) 이면 구현체 기본 동작을 따른다.
     * <ul>
     *   <li>Redisson: watchdog 이 메서드가 끝날 때까지 자동 연장</li>
     *   <li>Lettuce: distributed-lock.lettuce.lease-time 설정값</li>
     * </ul>
     * 0 이하(-1 제외)는 허용하지 않는다.
     */
    long leaseTime() default RedisLockService.DEFAULT_LEASE_TIME;

    /** waitTime, leaseTime 의 시간 단위. */
    TimeUnit timeUnit() default TimeUnit.SECONDS;
}
