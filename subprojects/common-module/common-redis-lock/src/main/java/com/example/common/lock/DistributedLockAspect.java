package com.example.common.lock;

import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;

/**
 * {@link DistributedLock} 이 붙은 메서드를 분산 락으로 감싼다.
 * 트랜잭션보다 바깥에서 락을 잡아야 커밋 이후에 락이 풀리므로 가장 높은 우선순위로 동작한다.
 * 빈 등록은 {@link com.example.common.lock.autoconfigure.DistributedLockAutoConfiguration} 이 담당한다.
 */
@Aspect
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DistributedLockAspect {

    private final RedisLockService redisLockService;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    public DistributedLockAspect(RedisLockService redisLockService) {
        this.redisLockService = redisLockService;
    }

    @Around("@annotation(com.example.common.lock.DistributedLock)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Method method = resolveMethod(joinPoint);
        DistributedLock distributedLock = AnnotatedElementUtils.findMergedAnnotation(method, DistributedLock.class);
        if (distributedLock == null) {
            throw new IllegalStateException("@DistributedLock 을 찾을 수 없습니다. method=" + method);
        }
        validateLeaseTime(method, distributedLock.leaseTime());
        String key = resolveKey(joinPoint, method, distributedLock.key());

        boolean acquired = acquire(key, distributedLock);
        if (!acquired) {
            throw new LockAcquisitionException(key);
        }

        try {
            return joinPoint.proceed();
        } finally {
            redisLockService.releaseLock(key);
        }
    }

    private boolean acquire(String key, DistributedLock distributedLock) {
        try {
            return redisLockService.tryLock(
                    key, distributedLock.waitTime(), distributedLock.leaseTime(), distributedLock.timeUnit());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LockAcquisitionException(key, e);
        }
    }

    private void validateLeaseTime(Method method, long leaseTime) {
        if (leaseTime != RedisLockService.DEFAULT_LEASE_TIME && leaseTime <= 0) {
            throw new IllegalArgumentException(
                    "DistributedLock leaseTime 은 0 보다 크거나 -1(기본값) 이어야 합니다. leaseTime=" + leaseTime
                            + ", method=" + method);
        }
    }

    private Method resolveMethod(ProceedingJoinPoint joinPoint) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        return AopUtils.getMostSpecificMethod(method, joinPoint.getTarget().getClass());
    }

    private String resolveKey(ProceedingJoinPoint joinPoint, Method method, String keyExpression) {
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                joinPoint.getTarget(), method, joinPoint.getArgs(), parameterNameDiscoverer);

        String key = parser.parseExpression(keyExpression).getValue(context, String.class);
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("DistributedLock key 가 비어 있습니다. expression=" + keyExpression);
        }
        return key;
    }
}
