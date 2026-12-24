package com.example.common.xa.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.example.common.xa.participant.XaBranchExecutor;
import com.example.common.xa.participant.XaParticipantController;
import com.example.common.xa.participant.XaParticipantExceptionHandler;
import javax.sql.XADataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class XaParticipantAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(XaParticipantAutoConfiguration.class))
        .withPropertyValues(
            "spring.datasource.url=jdbc:mysql://localhost:3306/test",
            "spring.datasource.username=root",
            "spring.datasource.password=secret");

    @Test
    void enabled_이면_XaBranchExecutor_와_xa_API_를_등록한다() {
        runner.withPropertyValues("twopc.xa.participant.enabled=true")
            .run(context -> {
                assertThat(context).hasSingleBean(XaBranchExecutor.class);
                assertThat(context).hasSingleBean(XaParticipantController.class);
                assertThat(context).hasSingleBean(XaParticipantExceptionHandler.class);
                // 일반 DataSource 자동 설정을 끄지 않도록 XADataSource 는 Bean 으로 노출하지 않는다
                assertThat(context).doesNotHaveBean(XADataSource.class);
            });
    }

    @Test
    void enabled_가_없으면_아무것도_등록하지_않는다() {
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(XaBranchExecutor.class);
            assertThat(context).doesNotHaveBean(XaParticipantController.class);
        });
    }

    @Test
    void 직접_정의한_XaBranchExecutor_가_있으면_그것을_쓴다() {
        runner.withPropertyValues("twopc.xa.participant.enabled=true")
            .withUserConfiguration(CustomExecutorConfig.class)
            .run(context -> assertThat(context.getBean(XaBranchExecutor.class))
                .isSameAs(context.getBean(CustomExecutorConfig.class).executor));
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomExecutorConfig {

        final XaBranchExecutor executor = new XaBranchExecutor(mock(XADataSource.class));

        @Bean
        XaBranchExecutor customXaBranchExecutor() {
            return executor;
        }
    }
}
