package com.example.twopc.point;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 2PC 참여자(point). 코디네이터(order)가 정한 Xid 로 자기 DB(point_2pc)에 XA 브랜치를 열어 포인트를 차감하고
 * PREPARE 까지 한 뒤, 코디네이터의 결정에 따라 {@code /xa/commit} 또는 {@code /xa/rollback} 한다.
 *
 * <p>XA 구성은 common-2pc-xa 자동 설정이 한다 ({@code twopc.xa.participant.enabled=true}).
 */
@SpringBootApplication
public class PointParticipantApplication {

    public static void main(String[] args) {
        SpringApplication.run(PointParticipantApplication.class, args);
    }
}
