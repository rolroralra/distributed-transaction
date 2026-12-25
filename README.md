# distributed-transaction

주문 → 재고 차감 → 포인트 사용 흐름으로 **모놀리식의 로컬 트랜잭션**과 **MSA 의 분산 트랜잭션 문제**를 비교하고,
동시성 제어(분산 락, 낙관적 락 재시도)와 분산 트랜잭션 패턴(2PC / TCC / SAGA)을 실험하는 프로젝트.

## 기술 스택

Java 17 · Spring Boot 3.5 · Spring Data JPA · MySQL · Redis (Redisson / Lettuce) · Testcontainers · Gradle (Kotlin DSL)

## 모듈

| 모듈 | 설명 |
|---|---|
| `server:monolithic` | 주문/상품/포인트가 한 DB·한 트랜잭션 안에 있는 모놀리식 (port 8080) |
| `server:order` | MSA 주문 서비스. 상품/포인트 서비스를 HTTP 로 호출 (port 8080) |
| `server:product` | MSA 상품(재고) 서비스 (port 8082) |
| `server:point` | MSA 포인트 서비스 (port 8081) |
| `server:msa-2pc:order` | 2PC 코디네이터. Atomikos 가 order DB 와 product/point 참여자를 하나의 JTA 트랜잭션으로 조율 (port 8090) |
| `server:msa-2pc:product`, `server:msa-2pc:point` | 2PC XA 참여자. 코디네이터의 Xid 로 자기 DB 에 XA 브랜치를 prepare / commit (port 8092 / 8091) |
| `common-module:common-2pc-xa` | HTTP 기반 XA 참여자 / 원격 XAResource 공통 모듈 |
| `common-module:common` | 공통 예외, DB 스키마/초기 데이터 SQL |
| [`common-module:common-redis-lock`](subprojects/common-module/common-redis-lock/README.md) | `@DistributedLock` Redis 분산 락 |
| [`common-module:common-optimistic-lock-retry`](subprojects/common-module/common-optimistic-lock-retry/README.md) | `@OptimisticLockRetry` 낙관적 락 충돌 재시도 |
| [`common-module:common-test`](subprojects/common-module/common-test/README.md) | Testcontainers MySQL/Redis 테스트 픽스처 |

## 빠른 시작

```bash
docker compose -f docker/docker-compose.yml up -d   # MySQL, Redis
./gradlew :server:monolithic:bootRun                # 모놀리식 실행
./gradlew test                                      # 전체 테스트 (Docker 필요)
```

API 예시는 [`http/monolithic.http`](http/monolithic.http), [`http/msa.http`](http/msa.http) (IntelliJ HTTP Client) 참고.

## 문서

- [실행 가이드](docs/getting-started.md) — 인프라, 애플리케이션 실행, 초기 데이터, 테스트
- [아키텍처](docs/architecture.md) — 모듈 구조, 주문 흐름, 도메인 모델, 동시성 제어
- [MSA 데이터 불일치 문제](docs/msa-consistency.md) — 분산 트랜잭션이 없을 때 생기는 문제와 해결 방향
- [2PC (Atomikos)](docs/msa-2pc.md) — Atomikos 코디네이터 + 서비스별 XA 참여자로 결제를 원자적으로 처리하는 `msa-2pc` 모듈과 한계

---

[다음: 실행 가이드 →](docs/getting-started.md)
