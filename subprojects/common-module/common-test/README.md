# common-test

통합 테스트에서 공통으로 쓰는 Testcontainers 설정(MySQL / Redis)을 `testFixtures` 로 제공한다.
어노테이션 하나로 컨테이너를 띄우고 접속 프로퍼티(`spring.datasource.*`, `spring.data.redis.*`)를 등록한다.

## 사용법

```kotlin
testImplementation(testFixtures(project(":common-module:common-test")))
```

테스트 클래스 또는 테스트용 `@Configuration` 에 붙인다.

```java
@SpringBootTest
@EnableMySQLContainer
@EnableRedisContainer
class OrderApiIntegrationTest { ... }
```

```java
@Configuration
@EnableRedisContainer
@ImportAutoConfiguration(RedisAutoConfiguration.class)
static class TestConfig { }
```

### 속성으로 컨테이너 설정 바꾸기

이미지 태그, 계정 정보 등을 어노테이션 속성으로 지정하면 그 값으로 컨테이너가 기동되고 프로퍼티도 같은 값으로 등록된다.

```java
@EnableRedisContainer(image = "redis:7.2-alpine", password = "secret")
@EnableMySQLContainer(image = "mysql:8.4", databaseName = "orders", username = "app", password = "app-pw")
```

#### `@EnableRedisContainer`

| 속성 | 기본값 | 설명 |
|---|---|---|
| `image` | `redis:7-alpine` | Docker 이미지(태그 포함) |
| `password` | `""` | 지정하면 `--requirepass` 로 기동하고 `spring.data.redis.password` 도 등록. 비어 있으면 인증 없음 |

등록되는 프로퍼티: `spring.data.redis.host`, `spring.data.redis.port`, (`password` 지정 시) `spring.data.redis.password`

#### `@EnableMySQLContainer`

| 속성 | 기본값 | 설명 |
|---|---|---|
| `image` | `mysql:8.0` | Docker 이미지(태그 포함). 공식 `mysql` 이 아닌 미러 이미지도 사용 가능 |
| `databaseName` | `commerce_example` | 생성할 데이터베이스 |
| `username` | `root` | 접속 계정 |
| `password` | `test` | 접속 비밀번호 |

등록되는 프로퍼티: `spring.datasource.url`, `spring.datasource.username`, `spring.datasource.password`

`image`, `databaseName`, `username` 이 비어 있으면 context 기동 시 `IllegalArgumentException` 이 발생한다.

## 컨테이너 수명

- **속성 조합마다 JVM 당 하나**만 기동된다. 같은 속성을 쓰는 테스트들은 Spring context 가 달라도 컨테이너를 공유하고,
  속성이 다르면 별도의 컨테이너가 뜬다.
- 컨테이너는 Spring Bean 이 아니므로 context 가 닫혀도 종료되지 않는다. JVM 종료 시 Testcontainers Ryuk 가 정리한다.
- 속성이 다르면 Spring 테스트 context 캐시도 분리되므로, 테스트마다 속성을 제각각 주면 context/컨테이너 기동 비용이 늘어난다.
  가능하면 기본값이나 모듈 공통 값을 쓰는 것이 좋다.

## 주의

- Docker 가 필요하다. Docker 29+ 에서는 Testcontainers `1.21.4` 이상이 필요하다(`extra["testcontainers.version"]`).
- MySQL readiness 확인에 JDBC 드라이버가 필요하므로, 사용하는 모듈의 test runtime classpath 에 `com.mysql:mysql-connector-j` 가 있어야 한다.
- Redisson starter 가 `spring.data.redis.*` 를 직접 읽기 때문에 `@ServiceConnection` 대신 `DynamicPropertyRegistrar` 로 프로퍼티를 주입한다.
- 지원하지 않는 것: Redis ACL username, 속성값의 `${...}` 플레이스홀더 치환.

---

[목차](../../../README.md)

관련 문서: [실행 가이드 - 테스트](../../../docs/getting-started.md#6-테스트)
