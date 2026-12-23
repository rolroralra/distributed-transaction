group = "com.example"
version = "0.0.1-SNAPSHOT"

// Docker 29+ 는 docker-java 의 기본 API 버전(1.32)을 거부하므로 1.21.4 이상 필요
extra["testcontainers.version"] = "1.21.4"

dependencies {
    implementation(project(":common-module:common"))
    implementation(project(":common-module:common-redis-lock"))
    implementation(project(":common-module:common-xa"))

    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // JTA 트랜잭션 매니저(Atomikos). Spring Boot 3 는 Atomikos 자동 설정을 제공하지 않고,
    // Atomikos 공식 starter(transactions-spring-boot3 6.0.0)는 Boot 3.4+ 와 호환되지 않아 코어 모듈로 직접 구성한다.
    // 기본 아티팩트는 javax.transaction 기반이므로 jakarta.transaction 용 classifier 를 사용한다.
    implementation("com.atomikos:transactions-jta:${property("atomikos.version")}:jakarta")
    implementation("com.atomikos:transactions-jdbc:${property("atomikos.version")}:jakarta")
    implementation("jakarta.transaction:jakarta.transaction-api")

    runtimeOnly("com.mysql:mysql-connector-j")

    testImplementation(testFixtures(project(":common-module:common-test")))
}

tasks.bootJar {
    enabled = true
}
