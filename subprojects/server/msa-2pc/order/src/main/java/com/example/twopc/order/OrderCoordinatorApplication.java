package com.example.twopc.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 2PC 코디네이터(order). Atomikos 가 하나의 JTA 트랜잭션으로 다음 3개 브랜치를 조율한다.
 *
 * <ul>
 *   <li>order DB (XA DataSource)</li>
 *   <li>product 서비스 (HTTP 로 연결된 XA 참여자)</li>
 *   <li>point 서비스 (HTTP 로 연결된 XA 참여자)</li>
 * </ul>
 *
 * 각 서비스는 자기 DB 만 다루고, order 는 Xid 와 commit / rollback 결정만 전달한다.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class OrderCoordinatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderCoordinatorApplication.class, args);
    }
}
