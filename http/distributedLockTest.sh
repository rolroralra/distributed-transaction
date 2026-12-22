### 참고: 분산 락 동시성 확인
# IntelliJ HTTP Client 는 요청을 순차 실행하므로 동시 요청은 터미널에서 확인한다.
# 새 주문을 만든 뒤(1번 실행) 아래 명령으로 같은 orderId 에 동시 요청을 보내면
# 한 요청이 락을 잡고 3초간 처리하는 동안 다른 요청은 최대 3초 대기 후
# - 락이 먼저 풀리면: 획득 후 COMPLETED 상태라 바로 반환
# - 대기 시간 초과 시: LockAcquisitionException 으로 실패
#
ORDER_ID=1;
for i in 1 2 3; do \
  curl -s -o /dev/null -w "%{http_code}\n" -X POST localhost:8080/order/place \
    -H 'Content-Type: application/json' -d "{\"orderId\": $ORDER_ID}" & \
done; wait