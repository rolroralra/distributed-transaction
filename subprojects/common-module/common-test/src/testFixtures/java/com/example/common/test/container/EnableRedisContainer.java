package com.example.common.test.container;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

/**
 * 테스트 클래스(또는 테스트용 {@code @Configuration})에 붙이면 Redis Testcontainer 를 띄우고 접속 프로퍼티를 등록한다.
 *
 * @see RedisContainerConfiguration
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(RedisContainerConfiguration.class)
public @interface EnableRedisContainer {
}
