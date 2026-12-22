package com.example.common.lock;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * 메서드 실행 전후로 Redisson 분산 락을 획득/해제한다.
 *
 * <pre>
 * &#64;DistributedLock(key = "'order:monolithic:' + #request.orderId()")
 * public void placeOrder(PlaceOrderRequest request) { ... }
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

    TimeUnit timeUnit() default TimeUnit.SECONDS;
}
