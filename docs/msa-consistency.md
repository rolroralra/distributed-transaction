# MSA 데이터 불일치 문제

## 문제

MSA 의 `order` 서비스는 결제를 다음 순서로 처리한다.

```mermaid
sequenceDiagram
    participant O as order (8080)
    participant PR as product (8082)
    participant PO as point (8081)
    O->>PR: POST /product/buy (재고 차감, commit)
    O->>PO: POST /point/use (포인트 사용, commit)
    O->>O: 주문 COMPLETED (commit)
```

세 단계가 **각 서비스의 로컬 트랜잭션**으로 따로 커밋되고, 실패 시 앞 단계를 되돌리는 보상 처리가 없다.

| 실패 지점 | 결과 |
|---|---|
| 포인트 사용 실패 (잔액 부족 등) | 재고만 차감됨, 주문 `CREATED` |
| 주문 완료 저장 실패 | 재고·포인트 모두 차감됨, 주문 `CREATED` |
| product 응답 유실 (타임아웃) | 재고 차감 여부를 order 가 알 수 없음 |

## 재현

[`http/msa.http`](../http/msa.http) 4~7번을 순서대로 실행한다.

1. 상품 2 × 60개 = 12,000원 주문 생성 (잔액 10,000원 초과)
2. 결제 → product 재고 차감은 커밋, point 사용은 실패 (`409 POINT_FAILED`)
3. `GET /product/2` → 재고 60개 감소
4. `GET /order/{id}` → 주문은 `CREATED` 그대로

모놀리식은 같은 시나리오에서 한 트랜잭션이 롤백되어 재고·포인트·주문 상태가 모두 유지된다
(`OrderApiIntegrationTest` 의 `포인트가_부족하면_롤백되어_재고와_주문상태가_유지된다`).

## 해결 방향

이 불일치를 다음 패턴으로 각각 해결해 보는 것이 이 프로젝트의 목표다.

| 패턴 | 방식 | 특징 |
|---|---|---|
| **2PC** | 코디네이터가 prepare → commit/rollback 을 모든 참여자에게 지시 | 강한 일관성. 참여자가 락을 오래 잡고, 코디네이터 장애에 취약 |
| **TCC** | 각 서비스가 Try(자원 예약) / Confirm / Cancel API 를 제공 | 애플리케이션 레벨 2PC. 예약 상태를 도메인에 모델링해야 함 |
| **SAGA** | 로컬 트랜잭션을 순서대로 커밋하고, 실패 시 보상 트랜잭션을 역순 실행 | 최종 일관성. Orchestration / Choreography 방식 |

- 2PC: [Atomikos 로 해결한 `msa-2pc` 모듈](msa-2pc.md)

어느 패턴이든 원격 호출은 재시도될 수 있으므로 product/point API 의 **멱등성**(요청 ID 기반 중복 처리 방지)이 함께 필요하다.

---

[← 이전: 아키텍처](architecture.md) · [목차](../README.md) · [다음: 2PC (Atomikos) →](msa-2pc.md)
