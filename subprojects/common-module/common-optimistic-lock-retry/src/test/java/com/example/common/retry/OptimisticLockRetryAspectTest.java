package com.example.common.retry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.OptimisticLockException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringJUnitConfig(OptimisticLockRetryAspectTest.TestConfig.class)
class OptimisticLockRetryAspectTest {

    /**
     * 트랜잭션 시작/커밋/롤백 횟수를 세고, 지정한 횟수만큼 커밋 시점 낙관적 락 충돌을 흉내 낸다.
     */
    static class CountingTransactionManager implements PlatformTransactionManager {

        final AtomicInteger begins = new AtomicInteger();
        final AtomicInteger commits = new AtomicInteger();
        final AtomicInteger rollbacks = new AtomicInteger();
        final AtomicInteger commitConflictsRemaining = new AtomicInteger();

        void reset() {
            begins.set(0);
            commits.set(0);
            rollbacks.set(0);
            commitConflictsRemaining.set(0);
        }

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            begins.incrementAndGet();
            return new SimpleTransactionStatus(true);
        }

        @Override
        public void commit(TransactionStatus status) {
            if (commitConflictsRemaining.getAndUpdate(n -> Math.max(n - 1, 0)) > 0) {
                throw new ObjectOptimisticLockingFailureException(Object.class, 1L);
            }
            commits.incrementAndGet();
        }

        @Override
        public void rollback(TransactionStatus status) {
            rollbacks.incrementAndGet();
        }
    }

    static class Target {

        final AtomicInteger calls = new AtomicInteger();
        final AtomicInteger failuresRemaining = new AtomicInteger();

        void reset(int failures) {
            calls.set(0);
            failuresRemaining.set(failures);
        }

        // CGLIB 프록시의 필드가 아닌 실제 대상 객체의 값을 읽기 위해 메서드로 조회한다.
        int calls() {
            return calls.get();
        }

        @OptimisticLockRetry(backoff = 0)
        @Transactional
        public String update() {
            calls.incrementAndGet();
            if (failuresRemaining.getAndDecrement() > 0) {
                throw new ObjectOptimisticLockingFailureException(Object.class, 1L);
            }
            return "ok";
        }

        @OptimisticLockRetry(maxAttempts = 5, backoff = 1)
        public void wrappedJpaException() {
            calls.incrementAndGet();
            if (failuresRemaining.getAndDecrement() > 0) {
                throw new IllegalStateException("wrapped", new OptimisticLockException("conflict"));
            }
        }

        @OptimisticLockRetry(backoff = 0)
        public void nonRetryable() {
            calls.incrementAndGet();
            throw new IllegalArgumentException("boom");
        }

        @OptimisticLockRetry(maxAttempts = 0)
        public void invalidMaxAttempts() {
            calls.incrementAndGet();
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    @EnableTransactionManagement
    static class TestConfig {

        @Bean
        OptimisticLockRetryAspect optimisticLockRetryAspect() {
            return new OptimisticLockRetryAspect();
        }

        @Bean
        CountingTransactionManager transactionManager() {
            return new CountingTransactionManager();
        }

        @Bean
        Target target() {
            return new Target();
        }
    }

    @Autowired
    Target target;

    @Autowired
    CountingTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        transactionManager.reset();
    }

    @AfterEach
    void clearTransactionState() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void 충돌이_발생하면_재시도하고_성공하면_결과를_반환한다() {
        target.reset(2);

        String result = target.update();

        assertThat(result).isEqualTo("ok");
        assertThat(target.calls()).isEqualTo(3);
    }

    @Test
    void 매_시도마다_새_트랜잭션에서_실행된다() {
        target.reset(2);

        target.update();

        assertThat(transactionManager.begins).hasValue(3);
        assertThat(transactionManager.rollbacks).hasValue(2);
        assertThat(transactionManager.commits).hasValue(1);
    }

    @Test
    void 커밋_시점에_발생한_충돌도_재시도한다() {
        target.reset(0);
        transactionManager.commitConflictsRemaining.set(1);

        String result = target.update();

        assertThat(result).isEqualTo("ok");
        assertThat(target.calls()).isEqualTo(2);
        assertThat(transactionManager.commits).hasValue(1);
    }

    @Test
    void 최대_시도_횟수를_넘으면_마지막_예외를_그대로_던진다() {
        target.reset(10);

        assertThatThrownBy(() -> target.update())
            .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(target.calls()).isEqualTo(3);
    }

    @Test
    void cause_체인에_재시도_대상_예외가_있으면_재시도한다() {
        target.reset(4);

        target.wrappedJpaException();

        assertThat(target.calls()).isEqualTo(5);
    }

    @Test
    void 재시도_대상이_아닌_예외는_바로_던진다() {
        target.reset(0);

        assertThatThrownBy(() -> target.nonRetryable())
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(target.calls()).isEqualTo(1);
    }

    @Test
    void 트랜잭션이_이미_활성화되어_있어도_재시도한다() {
        target.reset(2);
        TransactionSynchronizationManager.setActualTransactionActive(true);

        target.wrappedJpaException();

        assertThat(target.calls()).isEqualTo(3);
    }

    @Test
    void maxAttempts_가_1_미만이면_실행하지_않고_예외를_던진다() {
        target.reset(0);

        assertThatThrownBy(() -> target.invalidMaxAttempts())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("maxAttempts");

        assertThat(target.calls()).isEqualTo(0);
    }
}
