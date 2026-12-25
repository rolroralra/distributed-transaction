# common-2pc-xa

HTTP로 연결된 서비스들이 하나의 XA 2PC(two-phase commit) 트랜잭션에 참여하도록 돕는 공통 모듈.

| 역할 | 하는 일 | 이 모듈이 주는 것 |
|---|---|---|
| **참여자(participant)** | 자기 DB에서 작업하고 `PREPARE`까지 한 뒤, 코디네이터의 결정(commit/rollback)을 기다린다 | `XaBranchExecutor`, `/xa/*` API 자동 등록 |
| **코디네이터(coordinator)** | JTA 트랜잭션을 열고 참여자들을 묶어 최종 commit/rollback을 결정한다 | `XaParticipants`, Atomikos TM 자동 구성 |

설정은 Spring Boot 자동 설정이 한다. 서비스는 `application.yml`에 `twopc.xa.*`만 적으면 된다.
핵심 코드는 트랜잭션 매니저(TM)에 의존하지 않고, Atomikos는 클래스패스에 있을 때만 자동 설정된다.

## 먼저 알아둘 용어

- **Xid**: 전역 트랜잭션 ID(gtrid) + 브랜치 ID(bqual). TM이 만들고, 참여자는 받은 값을 그대로 쓴다.
- **브랜치(branch)**: 전역 트랜잭션 중 한 DB가 맡은 부분. 참여자 1개 = 브랜치 1개.
- **PREPARE**: "commit할 준비 완료"를 DB에 기록한 상태. 이후 commit/rollback 중 무엇이든 확실히 수행할 수 있다.
- **`XaBranchId`**: Xid를 HTTP(JSON)로 주고받기 위한 값 객체.

## 전체 흐름

```mermaid
sequenceDiagram
    autonumber
    participant App as Coordinator<br/>(XaParticipants)
    participant TM as JTA TM
    participant R as RemoteXaResource
    participant P as Participant
    participant DB as MySQL (XA)

    Note over App,DB: 1단계 - 작업 + PREPARE (업무 API)
    App->>TM: enlistResource(R)
    TM->>R: start(xid)
    App->>P: 업무 API 호출 (body: XaBranchId)
    P->>DB: XA START → 작업 → XA END → XA PREPARE
    alt 작업 성공
        P-->>App: 200 OK
        App->>R: markPrepared()
    else 작업 실패
        P->>DB: XA ROLLBACK (즉시)
        P-->>App: 에러 응답 → 예외 → 전체 롤백
    end

    Note over App,DB: 2단계 - commit / rollback (/xa/*)
    App->>TM: 트랜잭션 종료
    TM->>R: prepare(xid)
    R-->>TM: 이미 끝난 투표 결과 (XA_OK 또는 XA_RBROLLBACK)
    alt 모두 찬성
        TM->>R: commit(xid)
        R->>P: POST /xa/commit
        P->>DB: XA COMMIT
    else 하나라도 반대 / 예외
        TM->>R: rollback(xid)
        R->>P: POST /xa/rollback
        P->>DB: XA ROLLBACK
    end

    Note over TM,DB: 복구 - 코디네이터 재기동 시
    TM->>R: recover()
    R->>P: GET /xa/recover
    P->>DB: XA RECOVER
    DB-->>TM: PREPARE 상태 브랜치 목록 → 로그에 따라 commit / rollback
```

- 1단계(작업 + PREPARE)는 각 서비스의 **업무 API**가 맡는다.
- 이 모듈의 `/xa/*` API는 **2단계와 복구**만 맡는다.
- MySQL은 PREPARE된 브랜치가 커넥션을 닫아도 남아 있어서, prepare와 commit이 서로 다른 HTTP 요청이어도 된다.

## 의존성

```kotlin
implementation(project(":common-module:common-2pc-xa"))
```

역할에 따라 아래 의존성을 서비스에 추가한다. common-2pc-xa는 이것들을 `compileOnly`로만 갖고 있어서, 없으면 해당 자동 설정이 꺼진다.

| 역할 | 추가 의존성 |
|---|---|
| 참여자 | `runtimeOnly("com.mysql:mysql-connector-j")` |
| 코디네이터 (Atomikos) | `com.atomikos:transactions-jta:<버전>:jakarta`, `com.atomikos:transactions-jdbc:<버전>:jakarta`, `jakarta.transaction:jakarta.transaction-api`, `runtimeOnly("com.mysql:mysql-connector-j")` |

## 모듈 구조

```
com.example.common.xa
├── XaBranchId                          Xid ↔ JSON 변환 (양쪽 공통)
├── participant/                        참여자
│   ├── XaBranchExecutor                XA 브랜치 실행 + PREPARE, commit / rollback / recover
│   ├── XaParticipantController         /xa/commit, /xa/rollback, /xa/recover
│   ├── XaParticipantExceptionHandler   XA 실패 → 404 / 503
│   └── XaParticipantException
├── coordinator/                        코디네이터 (TM 무관)
│   ├── XaParticipants                  enlist → 업무 API 호출 → markPrepared 헬퍼
│   ├── XaParticipantRegistry           참여자 이름 → 클라이언트
│   ├── XaParticipantClient             /xa/* HTTP 클라이언트, HTTP 실패 → XAException
│   ├── RemoteXaResource                원격 참여자를 표현하는 XAResource
│   └── atomikos/                       Atomikos 전용
│       ├── RemoteXaTransactionalResource   복구용 Atomikos 리소스
│       └── AtomikosXaParticipantRecovery   기동 시 참여자를 복구 리소스로 등록
└── autoconfigure/                      Spring Boot 자동 설정
    ├── XaParticipantAutoConfiguration
    ├── XaCoordinatorAutoConfiguration  + XaCoordinatorProperties (twopc.xa.coordinator.*)
    └── AtomikosXaAutoConfiguration     + XaAtomikosProperties   (twopc.xa.atomikos.*)
```

서비스 코드에서 직접 쓰는 클래스는 세 개뿐이다. 나머지는 자동 설정이 만든다.

| 클래스 | 쓰는 쪽 | 용도 |
|---|---|---|
| `XaBranchId` | 양쪽 | 업무 API 요청에 담는 브랜치 ID |
| `XaBranchExecutor` | 참여자 | 업무 작업을 XA 브랜치로 실행 |
| `XaParticipants` | 코디네이터 | 참여자를 트랜잭션에 묶어 업무 API 호출 |

---

## 참여자(participant) 가이드

할 일은 두 가지다.

1. 자동 설정 켜기
2. 업무 API에서 `executeAndPrepare` 호출

### ① 자동 설정 켜기

```yaml
spring:
  datasource:                 # XA 브랜치도 이 접속 정보를 쓴다
    url: jdbc:mysql://127.0.0.1:3306/product_2pc
    username: root
    password: 1234

twopc:
  xa:
    participant:
      enabled: true
```

자동 설정(`XaParticipantAutoConfiguration`)이 등록하는 것은 아래와 같다.

| Bean | 내용 |
|---|---|
| `XaBranchExecutor` | `spring.datasource.*`로 `MysqlXADataSource`를 만들어 감싼다 |
| `XaParticipantController` | `/xa/commit`, `/xa/rollback`, `/xa/recover` |
| `XaParticipantExceptionHandler` | XA 실패를 `404` / `503`으로 변환 |

**설정 항목**

| 키 | 기본값 | 설명 |
|---|---|---|
| `twopc.xa.participant.enabled` | `false` | 참여자 자동 설정 사용 여부 (서블릿 웹 앱에서만 동작) |
| `spring.datasource.url` / `username` / `password` | - | XA 브랜치 접속 정보. 일반 DataSource와 같은 값을 쓴다 |

> **DataSource가 두 개가 된다.** 조회/JPA/스키마는 Spring Boot의 **일반 DataSource**(Hikari), XA 브랜치는 **`XaBranchExecutor` 내부 XADataSource**를 쓴다. 둘 다 같은 DB를 가리킨다.
> XADataSource를 Bean으로 노출하면 Spring Boot가 일반 DataSource 자동 설정을 끄기 때문에, 자동 설정은 이를 Bean으로 노출하지 않는다.

MySQL이 아닌 DB를 쓰면 `XaBranchExecutor` Bean을 직접 정의한다. 자동 설정은 직접 정의한 Bean을 우선한다.

```java
@Bean
XaBranchExecutor xaBranchExecutor() {
    return new XaBranchExecutor(myXaDataSource);   // XADataSource 는 Bean 으로 등록하지 않는다
}
```

### ② 업무 API 작성 (1단계)

요청 DTO에 `XaBranchId`를 받는다.

```java
public record PrepareBuyProductRequest(
    @NotNull XaBranchId xid,
    @NotEmpty List<@Valid Item> items
) { ... }
```

서비스에서 `executeAndPrepare`로 감싼다. 람다가 받는 `JdbcTemplate`은 XA 브랜치 커넥션에 묶여 있다.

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

`executeAndPrepare`가 정상 반환되면 브랜치는 PREPARE 상태다. 아직 commit된 것이 **아니다**.

### 참여자 규칙

| 규칙 | 이유 |
|---|---|
| 브랜치 작업은 **넘겨받은 `JdbcTemplate`으로만** 한다 | JPA나 `@Transactional`은 일반 DataSource를 써서 XA 브랜치에 포함되지 않는다 |
| 업무 검증 실패는 `RuntimeException`으로 던진다 | 브랜치를 즉시 롤백하고 예외를 그대로 전파한다. 코디네이터는 에러 응답을 받아 전체를 롤백한다 |
| 검증과 변경은 조건부 UPDATE 한 번에 (`... WHERE quantity >= ?`) | PREPARE 이후에는 업무 판단을 할 기회가 없다 |
| 브랜치 안의 작업은 짧게 | 갱신된 행의 락이 2단계가 끝날 때까지 유지된다 |
| `/xa/*` 경로는 외부에 노출하지 않는다 | 코디네이터만 호출해야 하는 내부 API다 |

### 동작 확인

```bash
# PREPARE 상태로 남은 브랜치 조회 (정상이면 2단계 후 빈 배열)
curl http://localhost:8092/xa/recover
```

### 실전 예시: point 서비스

`msa-2pc/point`가 포인트를 차감하는 1단계 API를 계층별로 보여준다. 요청은 아래 순서로 흐른다.

1. Controller: `XaBranchId`가 담긴 요청을 받는다.
2. Service: `executeAndPrepare`로 브랜치를 연다.
3. XaRepository: 브랜치의 `JdbcTemplate`으로 SQL을 실행한다.
4. ExceptionHandler: 업무 예외를 에러 응답으로 바꾼다.

**요청 DTO**: 코디네이터가 준 `XaBranchId`를 업무 데이터와 함께 받는다.

```java
public record PrepareUsePointRequest(
    @NotNull XaBranchId xid,
    @NotNull @Positive Long userId,
    @NotNull @Positive Long amount
) {

    public UsePointCommand toCommand() {
        return new UsePointCommand(userId, amount);
    }
}
```

**Controller**: 1단계 API. 응답이 200이면 코디네이터는 PREPARE가 끝났다고 판단한다.

```java
@PostMapping("/point/use/prepare")
public void prepareUse(@Valid @RequestBody PrepareUsePointRequest request) {
    pointService.prepareUse(request.xid(), request.toCommand());
}
```

**Service**: `@Transactional`을 붙이지 않는다. 트랜잭션 경계는 `executeAndPrepare`가 맡는다.

```java
@Service
@RequiredArgsConstructor
public class PointService {

    private final PointRepository pointRepository;       // 조회용 (JPA, 일반 DataSource)
    private final XaBranchExecutor xaBranchExecutor;     // 2PC 브랜치용

    public void prepareUse(XaBranchId branchId, UsePointCommand command) {
        xaBranchExecutor.executeAndPrepare(branchId, jdbcTemplate -> {
            PointXaRepository.use(jdbcTemplate, command.userId(), command.amount());
            return null;   // 돌려줄 값이 없으면 null
        });
    }

    @Transactional(readOnly = true)                      // 2PC와 무관한 조회는 평소처럼 JPA로
    public PointResult getPoint(Long userId) { ... }
}
```

**XaRepository**: 브랜치 커넥션에서 실행하는 SQL. 조건부 UPDATE로 검증과 차감을 한 번에 한다.

```java
public final class PointXaRepository {

    public static void use(JdbcTemplate jdbcTemplate, Long userId, Long amount) {
        int updated = jdbcTemplate.update(
            "UPDATE points SET amount = amount - ?, version = version + 1 WHERE user_id = ? AND amount >= ?",
            amount, userId, amount);
        if (updated > 0) {
            return;
        }
        Integer exists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM points WHERE user_id = ?", Integer.class, userId);
        if (exists == null || exists == 0) {
            throw new NotFoundException(Point.class);     // → 브랜치 롤백
        }
        throw new PointException("잔액이 부족합니다.");      // → 브랜치 롤백
    }
}
```

**ExceptionHandler**: 업무 예외는 서비스의 `GlobalExceptionHandler`가 4xx로 응답한다. XA 예외(`XaParticipantException`)는 모듈의 핸들러가 먼저 처리한다.

```java
@ExceptionHandler(PointException.class)
public ResponseEntity<ErrorResponse> handlePoint(PointException e) {
    return error(HttpStatus.CONFLICT, "POINT_REJECTED", e.getMessage());   // 코디네이터는 예외 → 전체 롤백
}
```

여러 행을 다루고 결과값을 돌려주는 경우는 `msa-2pc/product`의 `ProductService.prepareBuy`(위 ②의 예시)를 참고한다.

---

## 코디네이터(coordinator) 가이드

할 일은 두 가지다.

1. 자동 설정 켜기
2. JTA 트랜잭션 안에서 `XaParticipants.prepare()` 호출

### ① 자동 설정 켜기

[의존성](#의존성)의 Atomikos 의존성을 추가하고, `application.yml`에 참여자 목록을 적는다.

```yaml
spring:
  datasource:                 # 코디네이터 자신의 DB. Atomikos XA DataSource 로 만들어진다
    url: jdbc:mysql://127.0.0.1:3306/order_2pc
    username: root
    password: 1234

twopc:
  xa:
    coordinator:
      enabled: true
      participants:           # 키 = 참여자 이름
        productParticipant:
          url: http://localhost:8092
        pointParticipant:
          url: http://localhost:8091
    atomikos:
      transaction-manager-unique-name: order-2pc-tm
      log-base-dir: ./build/atomikos-logs
```

자동 설정이 등록하는 것은 아래와 같다. 모두 같은 타입의 Bean을 직접 정의하면 그것이 우선한다.

| Bean | 자동 설정 | 내용 |
|---|---|---|
| `XaParticipantRegistry` | `XaCoordinatorAutoConfiguration` | 참여자별 `XaParticipantClient` (`RestClient.Builder` 사용) |
| `XaParticipants` | `XaCoordinatorAutoConfiguration` | enlist → 업무 API 호출 → `markPrepared()` 헬퍼 |
| `UserTransactionService`, `UserTransactionManager` | `AtomikosXaAutoConfiguration` | Atomikos 코어 서비스와 JTA TM |
| `JtaTransactionManager` | `AtomikosXaAutoConfiguration` | Spring `@Transactional`이 쓰는 트랜잭션 매니저 |
| `AtomikosDataSourceBean` | `AtomikosXaAutoConfiguration` | 코디네이터 자신의 DB (`spring.datasource.*`) |
| `AtomikosXaParticipantRecovery` | `AtomikosXaAutoConfiguration` | 참여자를 Atomikos 복구 리소스로 등록 |

`XaCoordinatorAutoConfiguration`은 TM과 무관하다. Atomikos가 아닌 TM을 쓰면 jakarta `TransactionManager` Bean만 직접 정의하면 된다 (복구 리소스 등록은 그 TM 방식대로 따로 한다).

**설정 항목**

| 키 | 기본값 | 설명 |
|---|---|---|
| `twopc.xa.coordinator.enabled` | `false` | 코디네이터 자동 설정 사용 여부 |
| `twopc.xa.coordinator.participants.<이름>.url` | - | 참여자 base URL. 하나 이상 필수 |
| `twopc.xa.atomikos.transaction-manager-unique-name` | `xa-coordinator-tm` | TM 이름. 코디네이터마다 고유해야 한다 |
| `twopc.xa.atomikos.log-base-dir` | `./atomikos-logs` | 트랜잭션 로그 경로. 재기동 후에도 남아 있어야 복구된다 |
| `twopc.xa.atomikos.default-jta-timeout` | `10s` | 기본 트랜잭션 타임아웃 |
| `twopc.xa.atomikos.max-timeout` | `30s` | 트랜잭션 타임아웃 상한 |
| `twopc.xa.atomikos.datasource.enabled` | `true` | 자기 DB용 XA DataSource 생성 여부 |
| `twopc.xa.atomikos.datasource.unique-resource-name` | `xaDataSource` | XA 리소스 이름 |
| `twopc.xa.atomikos.datasource.max-pool-size` | `10` | 커넥션 풀 최대 크기 |

> **이름은 함부로 바꾸지 않는다.** 참여자 이름, `transaction-manager-unique-name`, `unique-resource-name`은 Xid와 트랜잭션 로그에 들어간다. 바꾸면 기존 로그로 복구할 수 없다.

HTTP 타임아웃은 Spring Boot 설정(`spring.http.client.connect-timeout`, `read-timeout`)을 따른다.

### ② `XaParticipants.prepare()` 호출

```java
@Transactional   // JtaTransactionManager 가 관리하는 트랜잭션
public void placeOrder(...) {
    long totalPrice = xaParticipants.prepare("productParticipant",
        branchId -> productClient.prepareBuy(branchId, items));   // 실패하면 예외 → 전체 롤백

    // 메서드가 정상 종료되면 TM이 prepare → commit(/xa/commit)을 진행한다
}
```

`prepare(name, call)`은 아래 순서로 동작한다.

1. 새 `RemoteXaResource`를 만들어 현재 JTA 트랜잭션에 enlist한다. 이때 TM이 Xid를 할당한다.
2. `call`에 브랜치 ID(`XaBranchId`)를 넘겨 참여자의 업무 API를 호출한다.
3. `call`이 예외 없이 끝나면 `markPrepared()`를 호출하고 결과를 돌려준다.

| 지켜야 할 것 | 어기면 |
|---|---|
| `@Transactional` **안에서** 호출 | `IllegalStateException` ("JTA 트랜잭션 안에서만 호출할 수 있습니다") |
| 참여자 이름은 `participants`의 키와 같게 | `IllegalArgumentException` ("등록되지 않은 XA 참여자입니다") |
| 업무 API 클라이언트는 HTTP 에러를 **예외로 던진다** | 실패가 성공으로 처리되어, 그 참여자의 작업이 빠진 채 나머지만 commit된다 |

### 자동 설정이 대신 해 주는 일

자동 설정 없이 구성하거나 동작을 이해하고 싶을 때 참고한다.

**enlist와 투표**: `XaParticipants.prepare()`는 아래 코드와 같다.

```java
RemoteXaResource resource = new RemoteXaResource(client);       // 트랜잭션마다 새 인스턴스
transactionManager.getTransaction().enlistResource(resource);   // 이 시점에 TM이 Xid를 할당

productClient.prepareBuy(resource.branchId(), request);         // 1단계
resource.markPrepared();                                         // 호출하지 않으면 TM.prepare()에서 반대표(XA_RBROLLBACK)
```

**복구 리소스 등록**: 코디네이터가 commit 결정 후 죽으면 참여자에 PREPARE 브랜치가 락을 잡은 채 남는다.
재기동 시 TM이 `recover()` → `/xa/recover`로 브랜치를 조회하고, 트랜잭션 로그에 따라 commit/rollback한다.
이를 위해 Atomikos 기동 후 참여자마다 아래처럼 등록한다 (`AtomikosXaParticipantRecovery`가 하는 일).

```java
Configuration.addResource(new RemoteXaTransactionalResource(client));
```

### 실전 예시: order 서비스

`msa-2pc/order`는 order DB와 product, point 두 참여자를 하나의 JTA 트랜잭션으로 묶는다. 서비스가 직접 작성한 것은 아래 세 가지뿐이다.

1. `application.yml`: 참여자 목록과 Atomikos 설정
2. `OrderService`: 업무 로직에서 `XaParticipants`를 호출한다.
3. 업무 API 클라이언트(`ProductClient`, `PointClient`): 참여자의 1단계 API를 호출한다.

**`application.yml`**: 참여자 URL은 업무 API 클라이언트와 같은 값을 쓴다.

```yaml
twopc:
  xa:
    coordinator:
      enabled: true
      participants:
        productParticipant:
          url: ${services.product.url}
        pointParticipant:
          url: ${services.point.url}
    atomikos:
      transaction-manager-unique-name: order-2pc-tm
      log-base-dir: ./build/atomikos-logs
      default-jta-timeout: 10s
      max-timeout: 30s
      datasource:
        unique-resource-name: orderXaDataSource
```

**`OrderService`**: 업무 코드는 "어느 참여자에게, 어떤 API를 호출할지"만 쓴다.

```java
static final String PRODUCT_PARTICIPANT = "productParticipant";   // participants 의 키와 같아야 한다
static final String POINT_PARTICIPANT = "pointParticipant";

private final XaParticipants xaParticipants;   // common-2pc-xa 자동 설정이 등록한 Bean

@Transactional   // order DB + product + point 를 하나의 트랜잭션으로
public void placeOrder(PlaceOrderCommand command) {
    Order order = orderRepository.findWithItemsById(command.orderId())
        .orElseThrow(() -> new NotFoundException(Order.class));

    if (order.isCompleted()) {
        return;
    }

    // 참여자 1: 재고 차감 + PREPARE. 결과(총 금액)를 다음 참여자 호출에 쓴다
    long totalPrice = xaParticipants.prepare(PRODUCT_PARTICIPANT,
        branchId -> productClient.prepareBuy(branchId, order.getItems()));

    // 참여자 2: 포인트 차감 + PREPARE
    xaParticipants.prepare(POINT_PARTICIPANT, branchId -> {
        pointClient.prepareUse(branchId, USER_ID, totalPrice);
        return null;
    });

    // 코디네이터 자신의 DB 변경도 같은 트랜잭션의 브랜치다
    order.complete();
    orderRepository.save(order);
}   // 정상 종료 → TM이 전체 prepare → commit. 중간에 예외 → 전체 rollback
```

**업무 API 클라이언트**: HTTP 에러는 예외로 바꿔 던져야 트랜잭션이 롤백된다.

```java
public void prepareUse(XaBranchId branchId, Long userId, Long amount) {
    RemoteCall.run(SERVICE_NAME, () -> restClient.post()
        .uri("/point/use/prepare")
        .contentType(MediaType.APPLICATION_JSON)
        .body(new PointPrepareUseRequest(branchId, userId, amount))   // XaBranchId 를 body에 담는다
        .retrieve()
        .toBodilessEntity());   // 4xx/5xx·연결 실패 → ExternalServiceException
}
```

---

## 참여자와 코디네이터를 함께 쓸 때

- 한 서비스에서 `twopc.xa.participant.enabled`와 `twopc.xa.coordinator.enabled`를 모두 켜도 Bean 충돌 없이 기동된다.
- 예를 들어 "자기 주문 흐름에서는 코디네이터, 다른 서비스의 요청에는 참여자"인 구성이 가능하다.
- 단, 두 역할은 **서로 독립**이다.

| 주의사항 | 이유 |
|---|---|
| **참여자로 호출된 요청 안에서 다른 참여자를 호출하지 않는다** (X → A → B 중첩 금지) | 트랜잭션 컨텍스트를 전파하지 않는다. A가 B를 부르려면 X와 무관한 새 JTA 트랜잭션을 열어야 해서, X가 롤백해도 B는 커밋될 수 있다 |
| 참여자 작업은 **`executeAndPrepare`가 넘겨준 `JdbcTemplate`으로만** 한다 | 코디네이터를 켜면 기본 DataSource가 Atomikos DataSource가 되어 JPA / `@Transactional`이 서비스 자신의 JTA 트랜잭션으로 동작한다. 여기서 쓴 내용은 호출한 코디네이터의 결정과 무관하게 커밋된다 |
| `twopc.xa.atomikos.transaction-manager-unique-name`을 **코디네이터마다 다르게** 설정한다 (기본값 `xa-coordinator-tm`) | MySQL `XA RECOVER`는 서버 전체의 PREPARE 브랜치를 돌려준다. 이 DB에는 자신이 코디네이터로 연 브랜치와 참여자로 연 브랜치가 섞여 있다. Atomikos는 TM 이름과 리소스 이름으로 자기 브랜치를 고르므로, 이름이 겹치면 복구 때 다른 코디네이터의 in-doubt 브랜치를 롤백할 수 있다 |
| `participants`의 키와 `twopc.xa.atomikos.datasource.unique-resource-name`이 겹치지 않게 한다 | 같은 이유. 리소스 이름이 branch qualifier에 들어간다 |
| **자기 자신을 `participants`에 등록하지 않는다** | 같은 DB에서 Atomikos 브랜치와 XA 브랜치가 서로 다른 MySQL 트랜잭션이 되어, 같은 행을 건드리면 lock wait timeout까지 서로 기다린다. 자기 DB는 Atomikos DataSource(JPA)로 직접 다룬다 |
| 락 대기 시간을 함께 조정한다 | 자신이 코디네이터로 잡은 락과, 다른 코디네이터의 결정을 기다리는 PREPARE 브랜치의 락이 같은 DB에 동시에 걸린다. `twopc.xa.atomikos.default-jta-timeout`(기본 10초)과 MySQL `innodb_lock_wait_timeout`을 같이 본다 |

그 밖에 알아둘 것:

- DB 커넥션 경로가 두 개다. Atomikos 풀(`twopc.xa.atomikos.datasource.max-pool-size`, 기본 10)과, 호출마다 물리 커넥션을 새로 여는 `XaBranchExecutor`.
- 인스턴스마다 `twopc.xa.atomikos.log-base-dir`을 따로 둔다.

---

## 실패 시나리오별 동작

**참여자 업무 검증 실패 (재고 부족 등)**

1. 참여자가 브랜치를 즉시 롤백하고 에러를 응답한다.
2. 코디네이터에서 예외가 나고 전체가 롤백된다.
3. 이 참여자에 대한 `/xa/rollback`은 `404`가 되지만 정상으로 처리된다.

**업무 API 타임아웃 (참여자는 PREPARE 완료)**

1. `markPrepared()`가 호출되지 않아 전체가 롤백된다.
2. `/xa/rollback`으로 참여자에 남은 브랜치를 정리한다.
3. rollback이 PREPARE보다 먼저 도착했다면, 남은 브랜치는 TM 복구 때 롤백된다.

**2단계 commit 중 참여자 다운**

1. 코디네이터가 `XAER_RMFAIL`을 받는다.
2. TM이 나중에 commit을 재시도한다.

**commit 결정 후 코디네이터 다운**

1. 참여자에 PREPARE 브랜치가 락을 잡은 채 남는다.
2. 코디네이터가 재기동되면 Atomikos가 트랜잭션 로그와 `/xa/recover` 결과를 맞춰 commit을 마친다.

## 자동 설정이 동작하지 않을 때

| 증상 | 원인 | 해결 |
|---|---|---|
| `/xa/*` 호출이 `404` (모든 요청) | `twopc.xa.participant.enabled` 누락 | `true`로 설정 |
| 기동 실패: `XaBranchExecutor` Bean 없음 | MySQL 드라이버가 클래스패스에 없음 | `mysql-connector-j` 추가, 또는 `XaBranchExecutor` 직접 정의 |
| 기동 실패: `jakarta.transaction.TransactionManager` Bean 없음 | Atomikos 의존성 누락 | Atomikos jakarta 아티팩트 추가, 또는 다른 TM Bean 정의 |
| 기동 실패: "XA 참여자가 없습니다" | `participants` 설정 누락 | `twopc.xa.coordinator.participants.<이름>.url` 설정 |
| 기동 실패: `XaParticipants` Bean 없음 | `twopc.xa.coordinator.enabled` 누락 (이때 `@Transactional`도 JTA가 아닌 일반 TM이 된다) | `true`로 설정 |

어떤 자동 설정이 켜졌는지는 `--debug`로 기동해 조건 평가 리포트(CONDITIONS EVALUATION REPORT)에서 `Xa*AutoConfiguration`을 찾아 확인한다.

---

## 레퍼런스

### HTTP API (참여자)

| Method | Path | Body | 설명 |
|---|---|---|---|
| `POST` | `/xa/commit` | `XaBranchId` | PREPARE된 브랜치 commit |
| `POST` | `/xa/rollback` | `XaBranchId` | PREPARE된 브랜치 rollback |
| `GET` | `/xa/recover` | - | PREPARE 상태 브랜치 목록 (`XaBranchId[]`) |

`XaBranchId` JSON. gtrid/bqual은 hex 문자열(각각 최대 64바이트)이다.

```json
{ "formatId": 4660, "globalTransactionId": "0a1b2c3d", "branchQualifier": "01" }
```

### 에러 매핑

| 참여자 상황 | HTTP 응답 | 코디네이터 `XAException.errorCode` |
|---|---|---|
| 브랜치 없음 (이미 처리됨 / prepare 안 됨) | `404` `XA_UNKNOWN_BRANCH` | `XAER_NOTA` (rollback이면 무시) |
| 그 외 XA·커넥션 오류 | `503` `XA_FAILED` | `XAER_RMFAIL` (TM이 재시도) |
| 응답 없음 (타임아웃, 연결 실패) | - | `XAER_RMFAIL` |

### 제약 사항

- MySQL XA 기준이다. PREPARE 상태가 커넥션 종료 후에도 유지되는 DB여야 한다.
- MySQL `XA RECOVER`는 서버 전체의 PREPARE 브랜치를 돌려준다. 다른 리소스의 브랜치는 코디네이터가 branch qualifier로 걸러야 한다 (Atomikos는 자동 처리).
- 참여자는 heuristic 결정을 내리지 않는다 (`forget`은 no-op). PREPARE 브랜치는 코디네이터가 결정할 때까지 락을 잡고 남는다.
- Atomikos 공식 starter(`transactions-spring-boot3` 6.0.0)는 Spring Boot 3.4+와 호환되지 않는다. 대신 `AtomikosXaAutoConfiguration`이 같은 구성을 한다. starter와 함께 쓰지 않는다.

## 참고

- 사용 예: `subprojects/server/msa-2pc/{order,product,point}`
- 자동 설정 테스트: `src/test/java/com/example/common/xa/autoconfigure`
- 설계 설명: [`docs/msa-2pc.md`](../../../docs/msa-2pc.md)

---

[목차](../../../README.md)

관련 문서: [2PC (Atomikos)](../../../docs/msa-2pc.md) · [MSA 데이터 불일치 문제](../../../docs/msa-consistency.md)
