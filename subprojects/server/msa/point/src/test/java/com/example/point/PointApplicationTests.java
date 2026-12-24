package com.example.point;

import com.example.common.test.container.EnableMySQLContainer;
import com.example.common.test.container.EnableRedisContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnableMySQLContainer
class PointApplicationTests {

    @Test
    void contextLoads() {
    }

}
