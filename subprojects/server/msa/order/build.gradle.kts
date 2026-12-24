group = "com.example"
version = "0.0.1-SNAPSHOT"

dependencies {
    implementation(project(":common-module:common"))
    implementation(project(":common-module:common-redis-lock"))

    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    runtimeOnly("com.mysql:mysql-connector-j")

    testImplementation(testFixtures(project(":common-module:common-test")))
}

tasks.bootJar {
    enabled = true
}
