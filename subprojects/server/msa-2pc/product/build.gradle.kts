group = "com.example"
version = "0.0.1-SNAPSHOT"

dependencies {
    implementation(project(":common-module:common"))
    implementation(project(":common-module:common-2pc-xa"))

    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // common-2pc-xa 자동 설정이 이 드라이버의 MysqlXADataSource 로 XA 브랜치를 연다.
    runtimeOnly("com.mysql:mysql-connector-j")

    testImplementation(testFixtures(project(":common-module:common-test")))
}

tasks.bootJar {
    enabled = true
}
