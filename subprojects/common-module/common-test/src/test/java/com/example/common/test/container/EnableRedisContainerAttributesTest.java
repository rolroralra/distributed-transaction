package com.example.common.test.container;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(EnableRedisContainerAttributesTest.Config.class)
class EnableRedisContainerAttributesTest {

    private static final String PASSWORD = "s3cret";

    @Configuration
    @EnableRedisContainer(image = "redis:7.2-alpine", password = PASSWORD)
    @ImportAutoConfiguration(RedisAutoConfiguration.class)
    static class Config {
    }

    @Autowired
    Environment environment;

    @Autowired
    StringRedisTemplate redisTemplate;

    @Test
    void 어노테이션의_password_가_프로퍼티로_등록된다() {
        assertThat(environment.getProperty("spring.data.redis.password")).isEqualTo(PASSWORD);
    }

    @Test
    void 등록된_프로퍼티로_인증에_성공한다() {
        redisTemplate.opsForValue().set("attr-test", "ok");

        assertThat(redisTemplate.opsForValue().get("attr-test")).isEqualTo("ok");
    }

    @Test
    void 어노테이션의_image_태그로_기동된다() {
        String serverInfo = redisTemplate.execute(
            (RedisConnection connection) -> connection.serverCommands().info("server").getProperty("redis_version"));

        assertThat(serverInfo).startsWith("7.2");
    }

    @Test
    void 비밀번호_없이는_접속할_수_없다() {
        RedisStandaloneConfiguration noAuth = new RedisStandaloneConfiguration(
            environment.getRequiredProperty("spring.data.redis.host"),
            environment.getRequiredProperty("spring.data.redis.port", Integer.class));
        LettuceConnectionFactory factory = new LettuceConnectionFactory(noAuth);
        factory.afterPropertiesSet();
        factory.start();
        try {
            assertThatThrownBy(() -> {
                try (RedisConnection connection = factory.getConnection()) {
                    connection.ping();
                }
            }).isInstanceOf(Exception.class);
        } finally {
            factory.destroy();
        }
    }
}
