package com.example.common.retry;

import jakarta.persistence.OptimisticLockException;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;

/**
 * {@link OptimisticLockRetry} 가 붙은 메서드를 낙관적 락 충돌 시 재실행한다.
 *
 * <p>순서: 분산 락(HIGHEST_PRECEDENCE) → 재시도(이 Aspect) → 트랜잭션(LOWEST_PRECEDENCE).
 * 트랜잭션 활성 여부와 상관없이 재시도 대상 예외(기본: 낙관적 락 예외)가 발생하면 try/catch 로 다시 실행한다.
 * 트랜잭션보다 바깥에 두면 매 시도마다 트랜잭션이 새로 시작/커밋되고, 커밋 시점에 발생하는 충돌도 잡을 수 있다.
 * 빈 등록은 {@link com.example.common.retry.autoconfigure.OptimisticLockRetryAutoConfiguration} 이 담당한다.
 */
@Slf4j
@Aspect
@Order(OptimisticLockRetryAspect.ORDER)
public class OptimisticLockRetryAspect {

    /** 분산 락 Aspect(HIGHEST_PRECEDENCE) 바로 안쪽, 트랜잭션 Advisor 보다 바깥. */
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 1;

    @Around("@annotation(com.example.common.retry.OptimisticLockRetry)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Method method = resolveMethod(joinPoint);
        OptimisticLockRetry retry = AnnotatedElementUtils.findMergedAnnotation(method, OptimisticLockRetry.class);
        if (retry == null) {
            throw new IllegalStateException("@OptimisticLockRetry 를 찾을 수 없습니다. method=" + method);
        }
        validate(method, retry);

        return proceedWithRetry(joinPoint, method, retry);
    }

    private Object proceedWithRetry(ProceedingJoinPoint joinPoint, Method method, OptimisticLockRetry retry)
        throws Throwable {
        int attempt = 1;
        while (true) {
            try {
                return joinPoint.proceed();
            } catch (Throwable e) {
                if (!isRetryable(e, retry.retryFor()) || attempt >= retry.maxAttempts()) {
                    throw e;
                }
                log.info("낙관적 락 충돌로 재시도합니다. attempt={}/{}, method={}, cause={}",
                    attempt, retry.maxAttempts(), method.getName(), e.getClass().getSimpleName());
                backoff(retry.backoff(), retry.timeUnit(), e);
                attempt++;
            }
        }
    }

    private static boolean isRetryable(Throwable e, Class<? extends Throwable>[] retryFor) {
        for (Throwable current = e; current != null; current = current.getCause()) {
            for (Class<? extends Throwable> type : retryFor) {
                if (type.isInstance(current)) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }

    private static void backoff(long backoff, TimeUnit timeUnit, Throwable lastError) throws Throwable {
        if (backoff <= 0) {
            return;
        }
        try {
            timeUnit.sleep(backoff);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            lastError.addSuppressed(interrupted);
            throw lastError;
        }
    }

    private static void validate(Method method, OptimisticLockRetry retry) {
        if (retry.maxAttempts() < 1) {
            throw new IllegalArgumentException(
                "OptimisticLockRetry maxAttempts 는 1 이상이어야 합니다. maxAttempts=" + retry.maxAttempts()
                    + ", method=" + method);
        }
        if (retry.backoff() < 0) {
            throw new IllegalArgumentException(
                "OptimisticLockRetry backoff 는 0 이상이어야 합니다. backoff=" + retry.backoff() + ", method=" + method);
        }
    }

    private static Method resolveMethod(ProceedingJoinPoint joinPoint) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        return AopUtils.getMostSpecificMethod(method, joinPoint.getTarget().getClass());
    }
}
