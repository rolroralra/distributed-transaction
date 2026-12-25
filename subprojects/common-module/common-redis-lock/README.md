# common-redis-lock

`@DistributedLock` 하나로 메서드를 Redis 분산 락으로 감싼다.

- 락 구현: Redisson(기본, watchdog 자동 연장) 또는 Lettuce(`SET NX` + TTL)
- 트랜잭션보다 바깥(`HIGHEST_PRECEDENCE`)에서 동작하므로 커밋이 끝난 뒤 락이 풀린다.
- `waitTime` 안에 락을 못 잡으면 `LockAcquisitionException`

## 사용법

```kotlin
implementation(project(":common-module:common-redis-lock"))
```

```java
@DistributedLock(key = "'order:' + #request.orderId()")
public void placeOrder(PlaceOrderRequest request) { ... }

// 최대 3초 대기, 획득 후 10초가 지나면 자동 만료
@DistributedLock(key = "'order:' + #request.orderId()", waitTime = 3, leaseTime = 10)
```

| 속성 | 기본값 | 설명 |
|---|---|---|
| `key` | (필수) | 락 키. 파라미터를 참조하는 SpEL |
| `waitTime` | `3` | 락 획득 최대 대기 시간 |
| `leaseTime` | `-1` | 락 보유 최대 시간. `-1`이면 Redisson은 자동 연장, Lettuce는 `lettuce.lease-time` |
| `timeUnit` | `SECONDS` | 시간 단위 |

## 설정

```yaml
spring.data.redis:
  host: localhost
  port: 6379

distributed-lock:
  enabled: true          # false 면 락 빈을 등록하지 않음
  provider: redisson     # redisson | lettuce
  lettuce:
    lease-time: 30s
    retry-interval: 50ms
```

---

[목차](../../../README.md)

관련 문서: [아키텍처 - 동시성 제어](../../../docs/architecture.md#동시성-제어) · [common-optimistic-lock-retry](../common-optimistic-lock-retry/README.md)
