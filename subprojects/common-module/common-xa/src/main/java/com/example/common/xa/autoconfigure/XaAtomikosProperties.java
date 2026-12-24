package com.example.common.xa.autoconfigure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Atomikos 트랜잭션 매니저 설정. {@link AtomikosXaAutoConfiguration} 이 사용한다.
 *
 * @param transactionManagerUniqueName 트랜잭션 매니저 이름. Xid 에 들어가므로 코디네이터마다 고유해야 하고, 바꾸면 기존 로그로 복구할 수 없다.
 * @param logBaseDir                   트랜잭션 로그 디렉터리. 코디네이터가 commit 결정 후 죽었을 때 재기동 시 이 로그로 복구한다.
 * @param defaultJtaTimeout            {@code @Transactional(timeout)} 을 지정하지 않은 트랜잭션의 타임아웃
 * @param maxTimeout                   트랜잭션 타임아웃 상한
 * @param datasource                   코디네이터 자신의 DB 를 위한 XA DataSource 설정
 */
@ConfigurationProperties(prefix = "twopc.xa.atomikos")
public record XaAtomikosProperties(
    @DefaultValue("xa-coordinator-tm") String transactionManagerUniqueName,
    @DefaultValue("./atomikos-logs") String logBaseDir,
    @DefaultValue("10s") Duration defaultJtaTimeout,
    @DefaultValue("30s") Duration maxTimeout,
    @DefaultValue DataSourceSettings datasource
) {

    /**
     * {@code spring.datasource.url / username / password} 로 Atomikos XA DataSource 를 만든다.
     *
     * @param enabled               false 면 만들지 않는다 (코디네이터에 자기 DB 가 없거나 직접 정의할 때)
     * @param uniqueResourceName    XA 리소스 이름. 바꾸면 기존 로그로 복구할 수 없다.
     * @param xaDataSourceClassName XADataSource 구현 클래스
     * @param maxPoolSize           커넥션 풀 최대 크기
     */
    public record DataSourceSettings(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("xaDataSource") String uniqueResourceName,
        @DefaultValue("com.mysql.cj.jdbc.MysqlXADataSource") String xaDataSourceClassName,
        @DefaultValue("10") int maxPoolSize
    ) {

    }
}
