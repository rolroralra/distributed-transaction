package com.example.common.xa.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.atomikos.icatch.config.Configuration;
import com.atomikos.icatch.config.UserTransactionService;
import com.example.common.xa.coordinator.XaParticipantClient;
import com.example.common.xa.coordinator.XaParticipantRegistry;
import com.example.common.xa.coordinator.XaParticipants;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.jta.JtaTransactionManager;

class XaCoordinatorAutoConfigurationTest {

    @TempDir
    Path logDir;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                AtomikosXaAutoConfiguration.class,
                XaCoordinatorAutoConfiguration.class))
            .withPropertyValues(
                "twopc.xa.atomikos.log-base-dir=" + logDir,
                "twopc.xa.atomikos.transaction-manager-unique-name=test-tm",
                // DB 연결 없이 검증하기 위해 코디네이터 자신의 XA DataSource 는 만들지 않는다
                "twopc.xa.atomikos.datasource.enabled=false");
    }

    @Test
    void enabled_이면_JTA_트랜잭션_매니저와_참여자를_구성하고_Atomikos_에_복구_리소스로_등록한다() {
        runner()
            .withPropertyValues(
                "twopc.xa.coordinator.enabled=true",
                "twopc.xa.coordinator.participants.productParticipant.url=http://localhost:8092",
                "twopc.xa.coordinator.participants.pointParticipant.url=http://localhost:8091")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(UserTransactionService.class);
                assertThat(context.getBean(PlatformTransactionManager.class)).isInstanceOf(JtaTransactionManager.class);
                assertThat(context).hasSingleBean(XaParticipants.class);

                XaParticipantRegistry registry = context.getBean(XaParticipantRegistry.class);
                assertThat(registry.clients())
                    .extracting(XaParticipantClient::participantName)
                    .containsExactlyInAnyOrder("productParticipant", "pointParticipant");

                assertThat(Configuration.getResource("productParticipant")).isNotNull();
                assertThat(Configuration.getResource("pointParticipant")).isNotNull();
            });
    }

    @Test
    void 참여자_설정이_없으면_기동에_실패한다() {
        runner()
            .withPropertyValues("twopc.xa.coordinator.enabled=true")
            .run(context -> assertThat(context).getFailure()
                .rootCause()
                .hasMessageContaining("twopc.xa.coordinator.participants"));
    }

    @Test
    void enabled_가_없으면_아무것도_등록하지_않는다() {
        runner()
            .withPropertyValues("twopc.xa.coordinator.participants.productParticipant.url=http://localhost:8092")
            .run(context -> {
                assertThat(context).doesNotHaveBean(UserTransactionService.class);
                assertThat(context).doesNotHaveBean(XaParticipants.class);
                assertThat(context).doesNotHaveBean(XaParticipantRegistry.class);
            });
    }
}
