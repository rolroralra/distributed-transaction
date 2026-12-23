group = "com.example"
version = "0.0.1-SNAPSHOT"

// Docker 29+ 는 docker-java 의 기본 API 버전(1.32)을 거부하므로 1.21.4 이상 필요
extra["testcontainers.version"] = "1.21.4"

dependencies {
    implementation(project(":common-module:common"))
    implementation(project(":common-module:common-xa"))

    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // XA 브랜치용 MysqlXADataSource 를 직접 생성하므로 컴파일 시점에도 필요하다.
    implementation("com.mysql:mysql-connector-j")

    testImplementation(testFixtures(project(":common-module:common-test")))
}

tasks.bootJar {
    enabled = true
}
