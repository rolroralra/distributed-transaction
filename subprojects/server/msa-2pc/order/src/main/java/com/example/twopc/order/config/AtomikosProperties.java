package com.example.twopc.order.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Atomikos 트랜잭션 매니저 설정.
 *
 * @param logBaseDir        트랜잭션 로그 디렉터리. 코디네이터가 PREPARE 이후 죽었을 때 재기동 시 이 로그로 복구한다.
 * @param defaultJtaTimeout {@code @Transactional(timeout)} 을 지정하지 않은 트랜잭션의 타임아웃
 * @param maxTimeout        트랜잭션 타임아웃 상한
 */
@ConfigurationProperties(prefix = "twopc.atomikos")
public record AtomikosProperties(
    @DefaultValue("order-2pc-tm") String transactionManagerUniqueName,
    @DefaultValue("./build/atomikos-logs") String logBaseDir,
    @DefaultValue("10s") Duration defaultJtaTimeout,
    @DefaultValue("30s") Duration maxTimeout
) {

}
