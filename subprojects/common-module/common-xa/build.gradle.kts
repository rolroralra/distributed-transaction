group = "com.example"
version = "0.0.1-SNAPSHOT"

// HTTP 기반 XA 참여자(participant) / 코디네이터 공통 모듈.
// - participant: 자기 DB 에서 XA 브랜치를 열고 prepare 까지 수행, /xa/commit · /xa/rollback · /xa/recover API 제공
// - coordinator: 원격 참여자를 JTA 트랜잭션에 enlist 할 수 있는 XAResource 구현
// 핵심 코드는 특정 트랜잭션 매니저에 의존하지 않는다. Atomikos 자동 설정은 Atomikos 가 클래스패스에 있을 때만 동작한다.
dependencies {
    api("org.springframework:spring-web")
    api("org.springframework:spring-webmvc")
    api("org.springframework:spring-jdbc")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("com.fasterxml.jackson.core:jackson-databind")

    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    // 선택 의존성: 사용하는 서비스가 직접 추가한다. 없으면 해당 자동 설정이 꺼진다.
    compileOnly("jakarta.transaction:jakarta.transaction-api")
    compileOnly("com.atomikos:transactions-jta:${property("atomikos.version")}:jakarta")
    compileOnly("com.atomikos:transactions-jdbc:${property("atomikos.version")}:jakarta")
    compileOnly("com.mysql:mysql-connector-j")

    testImplementation("jakarta.servlet:jakarta.servlet-api")   // WebApplicationContextRunner
    testImplementation("jakarta.transaction:jakarta.transaction-api")
    testImplementation("com.atomikos:transactions-jta:${property("atomikos.version")}:jakarta")
    testImplementation("com.atomikos:transactions-jdbc:${property("atomikos.version")}:jakarta")
    testImplementation("com.mysql:mysql-connector-j")
}

// 루트 build.gradle.kts 에서 모든 프로젝트의 jar 를 비활성화하므로, 라이브러리 모듈은 jar 를 다시 활성화한다.
tasks.jar {
    enabled = true
}
