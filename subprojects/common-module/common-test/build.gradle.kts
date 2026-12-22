plugins {
    `java-test-fixtures`
}

group = "com.example"
version = "0.0.1-SNAPSHOT"

// Docker 29+ 는 docker-java 의 기본 API 버전(1.32)을 거부하므로 1.21.4 이상 필요
extra["testcontainers.version"] = "1.21.4"

// 통합 테스트에서 공통으로 쓰는 Testcontainers 설정(MySQL / Redis)을 testFixtures 로 제공한다.
// 사용하는 모듈: testImplementation(testFixtures(project(":common-module:common-test")))
dependencies {
    testFixturesApi("org.springframework.boot:spring-boot-test")
    testFixturesApi("org.springframework:spring-test")
    testFixturesApi("org.testcontainers:testcontainers")
    testFixturesApi("org.testcontainers:mysql")

    // testFixtures 자체(어노테이션 속성 반영)를 검증하는 테스트용
    testImplementation("org.springframework.boot:spring-boot-starter-data-redis")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testRuntimeOnly("com.mysql:mysql-connector-j")
}

// 루트 build.gradle.kts 에서 모든 프로젝트의 jar 를 비활성화하므로,
// testFixtures 를 소비하는 모듈이 main jar 도 참조할 수 있도록 다시 활성화한다.
tasks.jar {
    enabled = true
}
