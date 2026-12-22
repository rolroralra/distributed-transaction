package com.example.common.lock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.common.lock.DistributedLock;
import com.example.common.lock.DistributedLockAspect;
import com.example.common.lock.LockAcquisitionException;
import com.example.common.lock.RedisLockService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(DistributedLockAspectTest.TestConfig.class)
class DistributedLockAspectTest {

    record Request(Long orderId) {
    }

    static class LockedTarget {
        private int calls = 0;

        public int calls() {
            return calls;
        }

        public void resetCalls() {
            calls = 0;
        }

        @DistributedLock(key = "'order:monolithic:' + #request.orderId()", waitTime = 5, timeUnit = TimeUnit.SECONDS)
        public String run(Request request) {
            calls++;
            return "ok";
        }

        @DistributedLock(key = "'order:monolithic:' + #request.orderId()")
        public void fail(Request request) {
            throw new IllegalStateException("boom");
        }

        @DistributedLock(key = "'order:lease:' + #request.orderId()", waitTime = 2, leaseTime = 10)
        public void withLeaseTime(Request request) {
            calls++;
        }

        @DistributedLock(key = "'order:lease:' + #request.orderId()", leaseTime = 0)
        public void invalidLeaseTime(Request request) {
            calls++;
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    @Import(DistributedLockAspect.class)
    static class TestConfig {
        @Bean
        LockedTarget lockedTarget() {
            return new LockedTarget();
        }
    }

    @MockitoBean
    RedisLockService redisLockService;

    @Autowired
    LockedTarget lockedTarget;

    @BeforeEach
    void setUp() {
        reset(redisLockService);
        lockedTarget.resetCalls();
    }

    @Test
    void SpEL_키로_락을_잡고_실행후_해제한다() throws Exception {
        when(redisLockService.tryLock("order:monolithic:1", 5L, RedisLockService.DEFAULT_LEASE_TIME, TimeUnit.SECONDS))
                .thenReturn(true);

        String result = lockedTarget.run(new Request(1L));

        assertThat(result).isEqualTo("ok");
        assertThat(lockedTarget.calls()).isEqualTo(1);
        verify(redisLockService).releaseLock("order:monolithic:1");
    }

    @Test
    void 락_획득_실패시_메서드를_실행하지_않고_예외를_던진다() throws Exception {
        when(redisLockService.tryLock(any(), anyLong(), anyLong(), any())).thenReturn(false);

        assertThatThrownBy(() -> lockedTarget.run(new Request(1L)))
                .isInstanceOf(LockAcquisitionException.class);

        assertThat(lockedTarget.calls()).isZero();
        verify(redisLockService, never()).releaseLock(any());
    }

    @Test
    void 메서드가_예외를_던져도_락을_해제한다() throws Exception {
        when(redisLockService.tryLock(eq("order:monolithic:2"), eq(3L), anyLong(), eq(TimeUnit.SECONDS))).thenReturn(true);

        assertThatThrownBy(() -> lockedTarget.fail(new Request(2L)))
                .isInstanceOf(IllegalStateException.class);

        verify(redisLockService).releaseLock("order:monolithic:2");
    }

    @Test
    void leaseTime_을_지정하면_구현체에_그대로_전달한다() throws Exception {
        when(redisLockService.tryLock("order:lease:1", 2L, 10L, TimeUnit.SECONDS)).thenReturn(true);

        lockedTarget.withLeaseTime(new Request(1L));

        assertThat(lockedTarget.calls()).isEqualTo(1);
        verify(redisLockService).releaseLock("order:lease:1");
    }

    @Test
    void leaseTime_이_0_이면_락을_시도하지_않고_예외를_던진다() throws Exception {
        assertThatThrownBy(() -> lockedTarget.invalidLeaseTime(new Request(1L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("leaseTime");

        assertThat(lockedTarget.calls()).isZero();
        verify(redisLockService, never()).tryLock(any(), anyLong(), anyLong(), any());
    }
}
