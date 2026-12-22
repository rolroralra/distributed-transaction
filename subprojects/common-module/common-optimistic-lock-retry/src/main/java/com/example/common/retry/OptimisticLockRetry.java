package com.example.common.retry;

import jakarta.persistence.OptimisticLockException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/**
 * JPA 낙관적 락(@Version) 충돌 예외가 발생하면 메서드를 다시 실행한다.
 *
 * <p>재시도는 {@code @Transactional} 바깥에서 동작해야 매 시도마다 새 트랜잭션에서 최신 version 을 읽는다.
 * Aspect 가 트랜잭션 Advisor 보다 먼저 실행되도록 순서가 지정되어 있으므로 같은 메서드에
 * {@code @Transactional} 과 함께 붙여도 된다. 트랜잭션 활성 여부는 검사하지 않으므로, 이미 시작된 바깥 트랜잭션
 * 안에서 호출되어도 재시도한다(이 경우 같은 영속성 컨텍스트/트랜잭션을 공유하므로 재시도 효과는 호출 구조에 따라 다르다).
 *
 * <pre>{@code
 * @OptimisticLockRetry
 * @Transactional
 * public void decrease(Long productId, Long quantity) { ... }
 * }</pre>
 *
 * <pre>{@code
 * // 최대 5번 시도, 시도 사이 100ms 대기
 * @OptimisticLockRetry(maxAttempts = 5, backoff = 100)
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OptimisticLockRetry {

    /** 최초 실행을 포함한 최대 시도 횟수. 1 이상이어야 한다. */
    int maxAttempts() default 3;

    /** 재시도 전 대기 시간. 0 이면 바로 재시도한다. */
    long backoff() default 50L;

    /** backoff 의 시간 단위. */
    TimeUnit timeUnit() default TimeUnit.MILLISECONDS;

    /**
     * 재시도 대상 예외. 발생한 예외가 이 타입(또는 하위 타입)이거나 cause 체인에 포함되면 재시도한다.
     * Spring 이 변환한 {@link OptimisticLockingFailureException} 과 변환 전의 JPA {@link OptimisticLockException} 이 기본값이다.
     */
    Class<? extends Throwable>[] retryFor() default {
        ObjectOptimisticLockingFailureException.class,
        OptimisticLockingFailureException.class,
        OptimisticLockException.class
    };
}
