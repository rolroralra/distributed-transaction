# 2PC (Atomikos 코디네이터 + 서비스별 XA 참여자)

[MSA 데이터 불일치 문제](msa-consistency.md)를 2PC 로 해결한다.

- 각 서비스는 **자기 DB 만** 다룬다.
- order 의 Atomikos 가 **코디네이터**로서 Xid 와 commit / rollback 결정만 전달한다.

| 모듈 | 역할 | 포트 | DB |
|---|---|---|---|
| `server:msa-2pc:order` | 코디네이터 (Atomikos) | 8090 | `order_2pc` |
| `server:msa-2pc:product` | 참여자 | 8092 | `product_2pc` |
| `server:msa-2pc:point` | 참여자 | 8091 | `point_2pc` |
| `common-module:common-2pc-xa` | XA 참여자 / 원격 XAResource 공통 코드 | - | - |

## 흐름

### 성공

```mermaid
sequenceDiagram
    participant O as order (Atomikos)
    participant ODB@{ "type": "database" } as order_2pc
    participant PR as product
    participant PRDB@{ "type": "database" } as product_2pc
    participant PO as point
    participant PODB@{ "type": "database" } as point_2pc

    Note over O,PODB: 1단계: 작업 + PREPARE
    O->>ODB: XA START, 주문 조회
    O->>PR: POST /product/buy/prepare {xid}
    PR->>PRDB: XA START → 재고 차감 → XA END → XA PREPARE
    PR-->>O: 200 {totalPrice}
    O->>PO: POST /point/use/prepare {xid}
    PO->>PODB: XA START → 포인트 차감 → XA END → XA PREPARE
    PO-->>O: 200
    O->>ODB: 주문 COMPLETED → XA END → XA PREPARE

    Note over O: commit 결정을 트랜잭션 로그에 기록

    Note over O,PODB: 2단계: COMMIT
    O->>ODB: XA COMMIT
    O->>PR: POST /xa/commit {xid}
    PR->>PRDB: XA COMMIT
    O->>PO: POST /xa/commit {xid}
    PO->>PODB: XA COMMIT
```

### 실패 (포인트 부족)

```mermaid
sequenceDiagram
    participant O as order (Atomikos)
    participant ODB@{ "type": "database" } as order_2pc
    participant PR as product
    participant PRDB@{ "type": "database" } as product_2pc
    participant PO as point
    participant PODB@{ "type": "database" } as point_2pc

    O->>ODB: XA START, 주문 조회
    O->>PR: POST /product/buy/prepare {xid}
    PR->>PRDB: XA START → 재고 차감 → XA END → XA PREPARE
    PR-->>O: 200
    O->>PO: POST /point/use/prepare {xid}
    PO->>PODB: XA START → 잔액 부족 → XA ROLLBACK
    PO-->>O: 409 잔액 부족

    Note over O,PODB: 전체 ROLLBACK
    O->>ODB: XA ROLLBACK
    O->>PR: POST /xa/rollback {xid}
    PR->>PRDB: XA ROLLBACK (재고 원복)
    O->>PO: POST /xa/rollback {xid}
    PO-->>O: 404 (이미 롤백됨, 무시)
```

## SQL 로 보기

참여자(product)가 `product_2pc` 에 실행하는 SQL 이다. Xid 는 `'gtrid', 'bqual'` 형식이다.

- gtrid: 글로벌 트랜잭션 ID. 모든 브랜치가 같은 값을 쓴다.
- bqual: 브랜치 ID. 참여자마다 다르다.

### 1단계: `POST /product/buy/prepare` (커넥션 A)

```sql
XA START 'order-tx-1', 'product';

UPDATE products
   SET quantity = quantity - 2, version = version + 1
 WHERE id = 2 AND quantity >= 2;

XA END 'order-tx-1', 'product';
XA PREPARE 'order-tx-1', 'product';
-- 커넥션 A 종료. PREPARE 된 브랜치와 행 락은 유지된다.
```

### 2단계: `POST /xa/commit` 또는 `/xa/rollback` (커넥션 B)

```sql
XA COMMIT 'order-tx-1', 'product';
-- 또는
XA ROLLBACK 'order-tx-1', 'product';
```

MySQL 은 PREPARE 된 XA 트랜잭션을 **다른 커넥션에서** commit / rollback 할 수 있다.
그래서 1단계와 2단계를 별도의 HTTP 요청으로 나눌 수 있다.

### 복구: `GET /xa/recover`

```sql
XA RECOVER;
-- +----------+--------------+--------------+-------------------+
-- | formatID | gtrid_length | bqual_length | data              |
-- +----------+--------------+--------------+-------------------+
-- |        1 |           10 |            7 | order-tx-1product |
-- +----------+--------------+--------------+-------------------+
```

코디네이터가 재기동하면 PREPARE 상태로 남은 브랜치를 조회해, 트랜잭션 로그대로 commit / rollback 한다.

> 실제 Xid 는 Atomikos 가 만들고(`gtrid` = TM 이름 + 순번, `bqual` = 리소스 이름 포함),
> HTTP 로는 hex 문자열(`XaBranchId`)로 주고받는다.

## 구성 요소

XA 구성은 common-2pc-xa 자동 설정이 한다. 각 서비스는 `application.yml` 에 `twopc.xa.*` 만 설정한다.

**코디네이터 (order)**

| 클래스 | 위치 | 역할 |
|---|---|---|
| `AtomikosXaAutoConfiguration` | common-2pc-xa | Atomikos + Spring `JtaTransactionManager`, order DB 의 XA DataSource |
| `RemoteXaTransactionalResource` | common-2pc-xa | 참여자를 Atomikos 리소스로 등록 (Xid 발급, 복구) |
| `XaParticipants` | common-2pc-xa | 참여자를 현재 트랜잭션에 enlist 하고 prepare 호출 |
| `OrderService#placeOrder` | order | product → point prepare → 주문 완료 (하나의 `@Transactional`) |

**참여자 (product, point)**

| 클래스 | 위치 | 역할 |
|---|---|---|
| `XaBranchExecutor` | common-2pc-xa | Xid 로 XA 브랜치 실행 + PREPARE, commit / rollback / recover |
| `XaParticipantController` | common-2pc-xa | `/xa/commit`, `/xa/rollback`, `/xa/recover` |
| `ProductXaRepository`, `PointXaRepository` | product, point | 조건부 UPDATE 로 검증 + 차감 |

## 결과

| 시나리오 | msa | msa-2pc |
|---|---|---|
| 포인트 부족 | 재고만 차감됨 | 전부 롤백 |
| 주문 완료 저장 실패 | 재고·포인트 차감됨 | 전부 롤백 |

- 테스트: `ProductXaParticipantTest`, `PointXaParticipantTest` (실제 MySQL XA), `OrderServiceXaCoordinatorTest`
- 수동 확인: [`http/msa-2pc.http`](../http/msa-2pc.http)

## 한계

| 항목 | 내용 |
|---|---|
| 락 | PREPARE 부터 COMMIT 까지 행 락 유지. 같은 상품 주문은 대기한다. |
| 코디네이터 장애 | 재기동 시 복구된다. 돌아오지 않으면 브랜치와 락이 계속 남는다. (자동 테스트 미검증) |
| commit 실패 | Atomikos 가 백그라운드에서 재시도. 그동안 서비스 간 데이터가 일시적으로 다르다. |
| 가용성 | 참여자 하나만 내려가도 결제 불가. 응답 시간은 가장 느린 참여자에 묶인다. |
| 재시도 | 같은 Xid 로 prepare 재요청 시 `XAER_DUPID`. 새 트랜잭션으로 다시 시도해야 한다. |
| DB | XA 지원 필요. MySQL 은 `XA RECOVER` 에 `XA_RECOVER_ADMIN` 권한 필요. |

## 구현 메모

- Atomikos 공식 starter(6.0.0)는 Spring Boot 3.4+ 와 호환되지 않아 코어 모듈(`jakarta` classifier)로 직접 구성했다.
- 참여자에서 `XADataSource` 를 Bean 으로 등록하면 Spring Boot 의 일반 DataSource 가 꺼지므로 Bean 으로 노출하지 않는다.
- MySQL `XA RECOVER` 는 서버 전체의 브랜치를 반환한다. 다른 리소스의 브랜치는 Atomikos 가 bqual 로 걸러낸다.

---

[← 이전: MSA 데이터 불일치 문제](msa-consistency.md) · [목차](../README.md)

관련 문서: [common-2pc-xa 모듈 (참여자 / 코디네이터 자동 설정)](../subprojects/common-module/common-2pc-xa/README.md) · [실행 가이드 - 애플리케이션 실행](getting-started.md#3-애플리케이션-실행)
