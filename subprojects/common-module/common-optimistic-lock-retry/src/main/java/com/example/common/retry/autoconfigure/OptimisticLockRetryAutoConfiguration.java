package com.example.common.retry.autoconfigure;

import com.example.common.retry.OptimisticLockRetryAspect;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * {@link com.example.common.retry.OptimisticLockRetry} 를 위한 자동 설정.
 * optimistic-lock-retry.enabled=false 면 Aspect 를 등록하지 않는다. (어노테이션은 무시되고 한 번만 실행)
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "optimistic-lock-retry", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OptimisticLockRetryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OptimisticLockRetryAspect optimisticLockRetryAspect() {
        return new OptimisticLockRetryAspect();
    }
}
