package com.example.common.retry.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.common.retry.OptimisticLockRetryAspect;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class OptimisticLockRetryAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(OptimisticLockRetryAutoConfiguration.class));

    @Test
    void 기본설정이면_Aspect_를_등록한다() {
        contextRunner.run(context -> assertThat(context).hasSingleBean(OptimisticLockRetryAspect.class));
    }

    @Test
    void enabled_가_false_면_Aspect_를_등록하지_않는다() {
        contextRunner
            .withPropertyValues("optimistic-lock-retry.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(OptimisticLockRetryAspect.class));
    }

    @Test
    void 사용자가_정의한_Aspect_가_있으면_그것을_사용한다() {
        OptimisticLockRetryAspect custom = new OptimisticLockRetryAspect();

        contextRunner
            .withBean("customAspect", OptimisticLockRetryAspect.class, () -> custom)
            .run(context -> {
                assertThat(context).hasSingleBean(OptimisticLockRetryAspect.class);
                assertThat(context.getBean(OptimisticLockRetryAspect.class)).isSameAs(custom);
            });
    }
}
