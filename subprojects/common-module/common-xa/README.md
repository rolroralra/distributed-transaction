# common-xa

HTTP로 연결된 서비스끼리 XA 2PC(two-phase commit)를 하기 위한 공통 모듈.

- **participant**: 코디네이터가 준 Xid로 자기 DB에 XA 브랜치를 열고 `PREPARE`까지 수행한다. 2단계용 API(`/xa/commit`, `/xa/rollback`, `/xa/recover`)를 제공한다.
- **coordinator**: 원격 참여자를 JTA 트랜잭션에 enlist할 수 있는 `XAResource` 구현(`RemoteXaResource`)과 HTTP 클라이언트(`XaParticipantClient`)를 제공한다.
- 특정 트랜잭션 매니저에 의존하지 않는다. Atomikos 연동 예시는 `msa-2pc/order`를 참고한다.

## 동작 흐름

```
Coordinator (JTA)                         Participant (MySQL XA)
-----------------                         ----------------------
enlist(RemoteXaResource) → start(xid)
업무 API 호출 (body에 XaBranchId 포함) ───▶ XA START → work → XA END → XA PREPARE
markPrepared()                     ◀─── 200 OK  (실패 시 브랜치 즉시 롤백 후 에러 응답)
TM.prepare()  → 이미 끝난 투표 반환
TM.commit()   ─ POST /xa/commit   ───────▶ XA COMMIT
   또는 rollback ─ POST /xa/rollback ────▶ XA ROLLBACK
복구 시 ─ GET /xa/recover ───────────────▶ XA RECOVER (PREPARE 상태 브랜치 목록)
```

1단계(작업 + prepare)는 각 서비스의 **업무 API**가 담당하고, 이 모듈의 `/xa/*` API는 2단계와 복구만 담당한다.
MySQL은 `PREPARE`된 XA 트랜잭션이 커넥션 종료 후에도 남아 있으므로, prepare와 commit/rollback이 서로 다른 HTTP 요청이어도 된다.

## 의존성

```kotlin
implementation(project(":common-module:common-xa"))
```

## 사용법: 참여자(participant)

### 1. `XaBranchExecutor` 등록 + `XaParticipantConfiguration` import

```java
@Configuration(proxyBeanMethods = false)
public class XaDataSourceConfig {

    @Bean
    public XaBranchExecutor xaBranchExecutor(DataSourceProperties properties) {
        MysqlXADataSource xaDataSource = new MysqlXADataSource();
        xaDataSource.setUrl(properties.determineUrl());
        xaDataSource.setUser(properties.determineUsername());
        xaDataSource.setPassword(properties.determinePassword());
        return new XaBranchExecutor(xaDataSource);   // XADataSource 는 Bean 으로 노출하지 않는다
    }
}
```

```java
@SpringBootApplication
@Import(XaParticipantConfiguration.class)   // /xa/commit, /xa/rollback, /xa/recover + 예외 핸들러 등록
public class ProductParticipantApplication { ... }
```

> `XADataSource`를 Bean으로 등록하면 Spring Boot가 일반 DataSource(Hikari) 자동 설정을 끈다.
> 조회/스키마는 일반 DataSource로, XA 브랜치는 `XaBranchExecutor` 내부의 XADataSource로 처리한다.

### 2. 업무 API에서 `executeAndPrepare` 호출

요청 body로 `XaBranchId`를 받고, 브랜치 커넥션에 바인딩된 `JdbcTemplate`으로 작업한다.

```java
public BuyProductResult prepareBuy(XaBranchId branchId, BuyProductCommand command) {
    long totalPrice = xaBranchExecutor.executeAndPrepare(branchId, jdbcTemplate -> {
        long sum = 0L;
        for (BuyProductCommand.Item item : command.items()) {
            long price = ProductXaRepository.findPrice(jdbcTemplate, item.productId());
            ProductXaRepository.decreaseStock(jdbcTemplate, item.productId(), item.quantity());
            sum += price * item.quantity();
        }
        return sum;
    });
    return new BuyProductResult(totalPrice);
}
```

- `work`에서 `RuntimeException`이 나면 브랜치를 즉시 롤백하고 예외를 그대로 던진다. 이후 코디네이터의 rollback 요청은 `404`(XAER_NOTA)가 되고, `RemoteXaResource`가 이를 정상으로 처리한다.
- `@Transactional`(JPA 등)은 이 커넥션에 참여하지 않는다. 브랜치 안의 작업은 반드시 넘겨받은 `JdbcTemplate`으로 수행한다.

## 사용법: 코디네이터(coordinator)

### 1. 참여자별 `XaParticipantClient` 생성

```java
new XaParticipantClient("productParticipant", restClientBuilder.clone().baseUrl(productUrl).build());
```

`participantName`은 `isSameRM` 판단과 복구 시 리소스 식별에 쓰이므로 참여자마다 고유해야 한다.

### 2. JTA 트랜잭션 안에서 enlist → 업무 API 호출 → `markPrepared()`

```java
RemoteXaResource resource = new RemoteXaResource(client);   // 트랜잭션마다 새 인스턴스
transactionManager.getTransaction().enlistResource(resource);

productClient.prepareBuy(resource.branchId(), request);     // 실패 시 예외 → 전체 롤백
resource.markPrepared();                                     // 호출하지 않으면 TM.prepare() 에서 반대표(XA_RBROLLBACK)
```

### 3. 복구용 리소스 등록 (트랜잭션 매니저별)

코디네이터가 재기동되면 트랜잭션 매니저가 `recover()` → `/xa/recover`로 PREPARE 상태 브랜치를 조회해 로그에 따라 commit/rollback한다.
Atomikos는 `XATransactionalResource`를 상속해 `refreshXAConnection()`에서 `new RemoteXaResource(client)`를 돌려주고 `Configuration.addResource(...)`로 등록한다.
(`msa-2pc/order`의 `RemoteXaTransactionalResource`, `RemoteXaParticipantRegistry` 참고)

## HTTP API (참여자)

| Method | Path | Body | 설명 |
|---|---|---|---|
| `POST` | `/xa/commit` | `XaBranchId` | PREPARE된 브랜치 commit |
| `POST` | `/xa/rollback` | `XaBranchId` | PREPARE된 브랜치 rollback |
| `GET` | `/xa/recover` | - | PREPARE 상태 브랜치 목록(`XaBranchId[]`) |

`XaBranchId`는 `Xid`를 JSON으로 표현한 값이다. gtrid/bqual은 hex 문자열(각각 최대 64바이트)이다.

```json
{ "formatId": 4660, "globalTransactionId": "0a1b2c3d", "branchQualifier": "01" }
```

## 에러 매핑

| 참여자 상황 | HTTP 응답 | 코디네이터 `XAException.errorCode` |
|---|---|---|
| 브랜치 없음 (이미 처리됨 / prepare 안 됨) | `404` `XA_UNKNOWN_BRANCH` | `XAER_NOTA` (rollback이면 무시) |
| 그 외 XA·커넥션 오류 | `503` `XA_FAILED` | `XAER_RMFAIL` (TM이 나중에 재시도) |
| 응답 없음 (타임아웃, 연결 실패) | - | `XAER_RMFAIL` |

## 제약 사항

- MySQL XA 기준으로 작성되었다. PREPARE 상태가 커넥션 종료 후에도 유지되는 DB여야 한다.
- MySQL `XA RECOVER`는 서버 전체의 PREPARE 브랜치를 돌려준다. 다른 리소스의 브랜치는 코디네이터가 branch qualifier로 걸러내야 한다(Atomikos는 자동으로 처리).
- 참여자는 heuristic 결정을 내리지 않는다(`forget`은 no-op). PREPARE 상태 브랜치는 코디네이터가 결정을 내릴 때까지 락을 잡고 남아 있다.

## 참고

- 사용 예: `subprojects/server/msa-2pc/{order,product,point}`
- 설계 설명: [`docs/msa-2pc.md`](../../../docs/msa-2pc.md)
