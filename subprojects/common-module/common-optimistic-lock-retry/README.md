# common-optimistic-lock-retry

`@OptimisticLockRetry` 하나로 JPA 낙관적 락(`@Version`) 충돌 시 메서드를 다시 실행한다.

- 재시도 대상: `OptimisticLockingFailureException`, `OptimisticLockException` (예외 자체 또는 cause 체인)
- Aspect 순서: 분산 락 → **재시도** → 트랜잭션. 매 시도마다 새 트랜잭션에서 최신 version 을 읽고, 커밋 시점 충돌도 재시도한다.

> **트랜잭션을 시작하는 가장 바깥 메서드에 붙인다.**
> 바깥 트랜잭션에 참여하는 메서드에 붙이면 충돌은 바깥 커밋 시점에 나므로 재시도되지 않는다.

## 사용법

```kotlin
implementation(project(":common-module:common-optimistic-lock-retry"))
```

```java
@Entity
public class Product {
    @Version
    private Long version;
}

@OptimisticLockRetry
@Transactional
public void placeOrder(PlaceOrderCommand command) { ... }

// 최대 5번 시도, 시도 사이 100ms 대기
@OptimisticLockRetry(maxAttempts = 5, backoff = 100)
```

| 속성 | 기본값 | 설명 |
|---|---|---|
| `maxAttempts` | `3` | 최초 실행 포함 최대 시도 횟수 |
| `backoff` | `50` | 재시도 전 대기 시간 (0 이면 바로 재시도) |
| `timeUnit` | `MILLISECONDS` | `backoff` 단위 |
| `retryFor` | 낙관적 락 예외 2종 | 재시도할 예외 타입 |

## 설정

```yaml
optimistic-lock-retry:
  enabled: true   # false 면 Aspect 를 등록하지 않음 (재시도 없이 1회 실행)
```

---

[목차](../../../README.md)

관련 문서: [아키텍처 - 동시성 제어](../../../docs/architecture.md#동시성-제어) · [common-redis-lock](../common-redis-lock/README.md)
