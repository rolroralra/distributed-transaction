package com.example.twopc.product;

import com.example.common.xa.participant.XaParticipantConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * 2PC 참여자(product). 코디네이터(order)가 정한 Xid 로 자기 DB(product_2pc)에 XA 브랜치를 열어 재고를 차감하고
 * PREPARE 까지 한 뒤, 코디네이터의 결정에 따라 {@code /xa/commit} 또는 {@code /xa/rollback} 한다.
 */
@SpringBootApplication
@Import(XaParticipantConfiguration.class)
public class ProductParticipantApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProductParticipantApplication.class, args);
    }
}
