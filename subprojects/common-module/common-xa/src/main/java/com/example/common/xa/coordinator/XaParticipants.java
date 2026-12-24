package com.example.common.xa.coordinator;

import com.example.common.xa.XaBranchId;
import jakarta.transaction.RollbackException;
import jakarta.transaction.SystemException;
import jakarta.transaction.Transaction;
import jakarta.transaction.TransactionManager;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;

/**
 * 현재 JTA 트랜잭션에 HTTP 참여자를 브랜치로 추가하고 1단계(작업 + prepare) 호출을 실행한다.
 *
 * <p>enlist → 업무 API 호출 → {@link RemoteXaResource#markPrepared()} 를 한 메서드로 묶는다.
 */
@RequiredArgsConstructor
public class XaParticipants {

    private final TransactionManager transactionManager;
    private final XaParticipantRegistry registry;

    /**
     * @param participantName 참여자 이름 ({@code twopc.xa.coordinator.participants} 의 키)
     * @param prepareCall     브랜치 Xid 로 참여자의 업무(prepare) API 를 호출하는 함수. 예외가 나면 JTA 트랜잭션 전체가 롤백된다.
     * @return prepareCall 의 결과
     */
    public <T> T prepare(String participantName, Function<XaBranchId, T> prepareCall) {
        RemoteXaResource resource = new RemoteXaResource(registry.client(participantName));
        enlist(resource);

        T result = prepareCall.apply(resource.branchId());
        resource.markPrepared();
        return result;
    }

    private void enlist(RemoteXaResource resource) {
        try {
            Transaction transaction = transactionManager.getTransaction();
            if (transaction == null) {
                throw new IllegalStateException("XA 참여자는 JTA 트랜잭션 안에서만 호출할 수 있습니다.");
            }
            if (!transaction.enlistResource(resource)) {
                throw new IllegalStateException("[" + resource.participantName() + "] JTA 트랜잭션에 enlist 하지 못했습니다.");
            }
        } catch (RollbackException | SystemException e) {
            throw new IllegalStateException("[" + resource.participantName() + "] JTA 트랜잭션에 enlist 하지 못했습니다.", e);
        }
    }
}
