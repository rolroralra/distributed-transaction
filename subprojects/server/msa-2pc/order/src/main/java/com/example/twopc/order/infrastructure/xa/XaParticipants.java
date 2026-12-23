package com.example.twopc.order.infrastructure.xa;

import com.example.common.xa.XaBranchId;
import com.example.common.xa.coordinator.RemoteXaResource;
import jakarta.transaction.RollbackException;
import jakarta.transaction.SystemException;
import jakarta.transaction.Transaction;
import jakarta.transaction.TransactionManager;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * 현재 JTA 트랜잭션에 HTTP 참여자를 브랜치로 추가하고 1단계(작업 + prepare) 호출을 실행한다.
 */
@Component
public class XaParticipants {

    private final TransactionManager transactionManager;
    private final RemoteXaParticipantRegistry registry;

    public XaParticipants(TransactionManager transactionManager, RemoteXaParticipantRegistry registry) {
        this.transactionManager = transactionManager;
        this.registry = registry;
    }

    /**
     * @param participantName 참여자 이름
     * @param prepareCall     브랜치 Xid 로 참여자의 업무(prepare) API 를 호출하는 함수. 예외가 나면 JTA 트랜잭션 전체가 롤백된다.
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
