group = "com.example"
version = "0.0.1-SNAPSHOT"

// Docker 29+ 는 docker-java 의 기본 API 버전(1.32)을 거부하므로 1.21.4 이상 필요
extra["testcontainers.version"] = "1.21.4"

dependencies {
    api("org.springframework:spring-aspects")
    api("org.springframework.boot:spring-boot-starter-data-redis")
    api("org.redisson:redisson-spring-boot-starter:${property("redisson.spring.boot.starter")}") {
        exclude(group = "org.redisson", module = "redisson-spring-data-42")
    }
    api("org.redisson:redisson-spring-data-35:${property("redisson.spring.boot.starter")}")

    // distributed-lock.* 설정의 IDE 자동완성 메타데이터 생성
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    // spring-boot-starter-test / junit-platform-launcher 는 루트 subprojects 블록에서 추가된다.
    testImplementation(testFixtures(project(":common-module:common-test")))
}

// 루트 build.gradle.kts 에서 모든 프로젝트의 jar 를 비활성화하므로,
// 다른 모듈이 의존하는 라이브러리 모듈인 common-redis-lock 은 jar 를 다시 활성화한다.
tasks.jar {
    enabled = true
}
