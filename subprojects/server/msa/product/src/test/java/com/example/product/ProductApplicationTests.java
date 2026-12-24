package com.example.product;

import com.example.common.test.container.EnableMySQLContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnableMySQLContainer
class ProductApplicationTests {

    @Test
    void contextLoads() {
    }

}
