package com.example.common.xa.coordinator.atomikos;

import com.atomikos.datasource.xa.XATransactionalResource;
import com.example.common.xa.coordinator.RemoteXaResource;
import com.example.common.xa.coordinator.XaParticipantClient;
import javax.transaction.xa.XAResource;

/**
 * Atomikos 에 등록하는 HTTP 참여자 리소스.
 *
 * <ul>
 *   <li>enlist 시: Atomikos 가 enlist 된 {@link RemoteXaResource} 와 {@code isSameRM} 으로 이 리소스를 찾아
 *       브랜치 Xid 를 만든다. branch qualifier 에 리소스 이름이 들어가므로 복구 시 자기 브랜치만 골라낼 수 있다.</li>
 *   <li>복구 시: {@link #refreshXAConnection()} 이 돌려준 리소스로 참여자의 {@code /xa/recover} 를 조회하고,
 *       트랜잭션 로그의 결정에 따라 commit / rollback 한다.</li>
 * </ul>
 */
public class RemoteXaTransactionalResource extends XATransactionalResource {

    private final XaParticipantClient client;

    public RemoteXaTransactionalResource(XaParticipantClient client) {
        super(client.participantName());
        this.client = client;
    }

    @Override
    protected XAResource refreshXAConnection() {
        return new RemoteXaResource(client);
    }
}
