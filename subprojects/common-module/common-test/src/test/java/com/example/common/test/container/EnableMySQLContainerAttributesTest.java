package com.example.common.test.container;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(EnableMySQLContainerAttributesTest.Config.class)
class EnableMySQLContainerAttributesTest {

    private static final String DATABASE = "custom_db";
    private static final String USERNAME = "app_user";
    private static final String PASSWORD = "app_pw";

    @Configuration
    @EnableMySQLContainer(image = "mysql:8.4", databaseName = DATABASE, username = USERNAME, password = PASSWORD)
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class})
    static class Config {
    }

    @Autowired
    Environment environment;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 어노테이션의_계정정보가_프로퍼티로_등록된다() {
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo(USERNAME);
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo(PASSWORD);
        assertThat(environment.getProperty("spring.datasource.url")).contains("/" + DATABASE);
    }

    @Test
    void 어노테이션의_database_와_user_로_접속된다() {
        assertThat(jdbcTemplate.queryForObject("SELECT DATABASE()", String.class)).isEqualTo(DATABASE);
        assertThat(jdbcTemplate.queryForObject("SELECT SUBSTRING_INDEX(CURRENT_USER(), '@', 1)", String.class))
            .isEqualTo(USERNAME);
    }

    @Test
    void 어노테이션의_image_태그로_기동된다() {
        assertThat(jdbcTemplate.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4");
    }
}
