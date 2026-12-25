# 아키텍처

## 모듈 구조

```mermaid
graph TD
    subgraph server
        M[monolithic]
        O[order] -->|HTTP| PR[product]
        O -->|HTTP| PO[point]
    end
    subgraph common-module
        C[common]
        L[common-redis-lock]
        R[common-optimistic-lock-retry]
        T[common-test]
    end
    M --> C & L & R
    O --> C & L
    PR --> C
    PO --> C
    M -. test .-> T
```

각 서버는 레이어드 구조를 따른다.

```
controller      요청/응답 DTO, @DistributedLock
application     유스케이스, 트랜잭션 경계, Command/Result DTO
domain          엔티티와 도메인 규칙
infrastructure  Repository, 외부 서비스 Client
```

## 주문 흐름

주문은 **생성**과 **결제** 두 단계로 나뉜다.

1. `POST /order` — 주문과 주문상품을 `CREATED` 상태로 저장 (재고/포인트 차감 없음)
2. `POST /order/place` — 상품별 재고 차감 → 총액만큼 포인트 사용 → 주문 `COMPLETED`

이미 `COMPLETED` 인 주문은 바로 반환해 **결제를 멱등하게** 처리한다.

### 모놀리식

```mermaid
sequenceDiagram
    participant C as Client
    participant OC as OrderController
    participant OS as OrderService
    participant DB as MySQL (commerce_example)
    C->>OC: POST /order/place
    Note over OC: @DistributedLock order:monolithic:{id}
    OC->>OS: placeOrder
    Note over OS: @OptimisticLockRetry + @Transactional
    OS->>DB: 주문+주문상품 조회 (fetch join)
    OS->>DB: 재고 차감 (Product @Version)
    OS->>DB: 포인트 차감 (Point @Version)
    OS->>DB: 주문 COMPLETED
    OS-->>OC: commit
```

한 DB 의 한 트랜잭션이므로 중간에 실패하면 **전부 롤백**된다.

### MSA

order 서비스가 product/point 서비스를 순서대로 HTTP 호출한다. 각 호출은 서비스별 로컬 트랜잭션으로만 보호되며,
원격 호출 동안 DB 커넥션을 점유하지 않도록 `placeOrder` 전체를 트랜잭션으로 묶지 않는다.
그 결과 생기는 불일치는 [MSA 데이터 불일치 문제](msa-consistency.md) 참고.

## 도메인 모델 (모놀리식)

```mermaid
classDiagram
    Order "1" *-- "1..*" OrderItem : cascade ALL, orphanRemoval
    OrderItem ..> Product : productId (ID 참조)
    class Order {
        Long id
        OrderStatus status
        +create(List~OrderLine~) Order$
        +complete()
    }
    class OrderItem {
        Long productId
        Long quantity
    }
    class Product {
        Long quantity
        Long price
        Long version
    }
    class Point {
        Long userId
        Long amount
        Long version
    }
```

- `Order` 는 Aggregate Root 로 `OrderItem` 의 생성/저장/삭제를 cascade 로 관리한다.
  `OrderItem` 은 `Order.create` 로만 생성되고, `Order` 를 `@ManyToOne(LAZY)` 로 참조한다.
- `Product`, `Point` 는 다른 Aggregate 이므로 ID 로만 참조한다.
- 결제 시 `OrderRepository.findWithItemsById` (`@EntityGraph`) 로 주문과 주문상품을 단일 쿼리로 조회한다.
  `hibernate.default_batch_fetch_size: 100` 으로 목록 조회 시 N+1 을 완화한다.

## 동시성 제어

결제는 두 단계의 락으로 보호한다.

| 계층 | 수단 | 막는 것 |
|---|---|---|
| 주문 단위 | `@DistributedLock` (Redis) | **같은 주문**에 대한 동시 결제 (중복 차감) |
| 자원 단위 | `@Version` + `@OptimisticLockRetry` | **다른 주문**이 같은 상품 재고/포인트를 동시에 갱신 (lost update) |

Aspect 실행 순서는 다음과 같다.

```
분산 락 획득 → 재시도 루프 → 트랜잭션 시작 → ... → 커밋 → (충돌 시 새 트랜잭션으로 재시도) → 분산 락 해제
```

- 락이 트랜잭션보다 바깥이므로 **커밋이 끝난 뒤 락이 풀린다.** 다음 요청은 항상 커밋된 상태를 읽는다.
- 재시도가 트랜잭션보다 바깥이므로 매 시도마다 새 트랜잭션에서 최신 `version` 을 읽고, 커밋 시점 충돌도 재시도한다.

설정과 옵션은 모듈 README 참고.

- [common-redis-lock](../subprojects/common-module/common-redis-lock/README.md)
- [common-optimistic-lock-retry](../subprojects/common-module/common-optimistic-lock-retry/README.md)

---

[← 이전: 실행 가이드](getting-started.md) · [목차](../README.md) · [다음: MSA 데이터 불일치 문제 →](msa-consistency.md)
