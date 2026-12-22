group = "com.example"
version = "0.0.1-SNAPSHOT"

// Docker 29+ 는 docker-java 의 기본 API 버전(1.32)을 거부하므로 1.21.4 이상 필요
extra["testcontainers.version"] = "1.21.4"

dependencies {
    implementation(project(":common-module:common"))
    implementation(project(":common-module:common-redis-lock"))
    implementation(project(":common-module:common-optimistic-lock-retry"))

    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation("org.springframework.boot:spring-boot-starter-web")

    runtimeOnly("com.mysql:mysql-connector-j")

    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:mysql")
}

tasks.bootJar {
    enabled = true
}
