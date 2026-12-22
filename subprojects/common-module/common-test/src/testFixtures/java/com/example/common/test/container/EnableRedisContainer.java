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
 * <pre>{@code
 * @EnableRedisContainer(image = "redis:7.2-alpine", password = "secret")
 * }</pre>
 *
 * <p>같은 속성 조합은 JVM 안에서 컨테이너 하나를 공유하고, 속성이 다르면 별도의 컨테이너가 기동된다.
 *
 * @see RedisContainerConfiguration
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(RedisContainerConfiguration.class)
public @interface EnableRedisContainer {

    /** Docker 이미지(태그 포함). */
    String image() default RedisContainerConfiguration.DEFAULT_IMAGE;

    /** {@code requirepass} 로 설정할 비밀번호. 비어 있으면 인증 없이 기동한다. */
    String password() default "";
}
