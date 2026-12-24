package com.example.order;

import com.example.common.test.container.EnableMySQLContainer;
import com.example.common.test.container.EnableRedisContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnableMySQLContainer
@EnableRedisContainer
class OrderApplicationTests {

    @Test
    void contextLoads() {
    }

}
