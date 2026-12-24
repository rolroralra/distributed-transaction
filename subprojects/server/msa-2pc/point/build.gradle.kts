group = "com.example"
version = "0.0.1-SNAPSHOT"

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
