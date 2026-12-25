# 실행 가이드

## 1. 사전 준비

- JDK 17
- Docker (로컬 MySQL/Redis 실행, Testcontainers 통합 테스트)

## 2. 인프라 실행

```bash
docker compose -f docker/docker-compose.yml up -d
```

| 서비스 | 포트 | 계정 |
|---|---|---|
| MySQL | 3306 | `root` / `1234` |
| Redis | 6379 | 없음 |

> `docker-compose.yml` 은 `platform: linux/arm64/v8` 로 고정되어 있다. x86 환경이면 해당 줄을 지운다.

## 3. 애플리케이션 실행

### 모놀리식

```bash
./gradlew :server:monolithic:bootRun
```

- DB: `commerce_example` (port 8080)

### MSA

point → product → order 순서로 각각 다른 터미널에서 실행한다.

```bash
./gradlew :server:point:bootRun     # 8081, point_example
./gradlew :server:product:bootRun   # 8082, product_example
./gradlew :server:order:bootRun     # 8080, order_example
```

- DB 는 `createDatabaseIfNotExist=true` 로 없으면 자동 생성된다.
- 모놀리식과 MSA order 서비스가 모두 8080 을 쓰므로 동시에 띄우지 않는다.

### MSA 2PC (Atomikos)

참여자 → 코디네이터 순서로 각각 다른 터미널에서 실행한다 ([설명](msa-2pc.md)).

```bash
./gradlew :server:msa-2pc:point:bootRun     # 8091, point_2pc (XA 참여자)
./gradlew :server:msa-2pc:product:bootRun   # 8092, product_2pc (XA 참여자)
./gradlew :server:msa-2pc:order:bootRun     # 8090, order_2pc (Atomikos 코디네이터)
```

## 4. 초기 데이터

모든 서버가 `ddl-auto: create` 를 사용하므로 **재시작할 때마다 데이터가 초기화**된다.
monolithic, product, point 는 테이블 생성 후 `spring.sql.init` 으로 아래 데이터를 적재한다 (order 는 빈 테이블로 시작).

| 테이블 | 데이터 |
|---|---|
| points | userId=1, amount=10,000 |
| products | id=1 (quantity=100, price=100), id=2 (quantity=100, price=200) |

모놀리식의 스키마/데이터 SQL 은 `subprojects/common-module/common/src/main/resources/sql/mysql/` 에 있다.

## 5. API 호출

IntelliJ HTTP Client 로 위에서부터 순서대로 실행한다.

- [`http/monolithic.http`](../http/monolithic.http) — 주문 생성, 결제, 멱등 재결제, 실패 케이스
- [`http/msa.http`](../http/msa.http) — MSA 정상 흐름과 [데이터 불일치 재현](msa-consistency.md)
- [`http/msa-2pc.http`](../http/msa-2pc.http) — 같은 불일치 시나리오를 [2PC 로 해결](msa-2pc.md)
- [`http/distributedLockTest.sh`](../http/distributedLockTest.sh) — 같은 주문에 동시 결제 요청 (분산 락 확인)

| 서버 | API |
|---|---|
| monolithic / order | `POST /order`, `POST /order/place`, `GET /order/{orderId}` (order 만) |
| product | `POST /product/buy`, `GET /product/{productId}` |
| point | `POST /point/use`, `GET /point/{userId}` |

## 6. 테스트

```bash
./gradlew test                          # 전체
./gradlew :server:monolithic:test       # 모듈 단위
```

통합 테스트는 `common-test` 의 `@EnableMySQLContainer`, `@EnableRedisContainer` 로 Testcontainers 를 띄우므로
로컬 MySQL/Redis 없이 Docker 만 있으면 된다.

---

[← 이전: 프로젝트 소개](../README.md) · [다음: 아키텍처 →](architecture.md)
