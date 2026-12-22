group = "com.example"
version = "0.0.1-SNAPSHOT"


// 루트 build.gradle.kts 에서 모든 프로젝트의 jar 를 비활성화하므로,
// 다른 모듈이 의존하는 라이브러리 모듈인 common 은 jar 를 다시 활성화한다.
tasks.jar {
    enabled = true
}
