group = "com.example"
version = "0.0.1-SNAPSHOT"

dependencies {
    api("org.springframework:spring-aspects")
    api("org.springframework:spring-tx")
    api("jakarta.persistence:jakarta.persistence-api")
    implementation("org.springframework:spring-orm")

    // optimistic-lock-retry.* 설정의 IDE 자동완성 메타데이터 생성
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    // spring-boot-starter-test / junit-platform-launcher 는 루트 subprojects 블록에서 추가된다.
    // JPA 환경에서 실제로 던져지는 ObjectOptimisticLockingFailureException 으로 테스트
    testImplementation("org.springframework:spring-orm")
}

// 루트 build.gradle.kts 에서 모든 프로젝트의 jar 를 비활성화하므로,
// 다른 모듈이 의존하는 라이브러리 모듈은 jar 를 다시 활성화한다.
tasks.jar {
    enabled = true
}
