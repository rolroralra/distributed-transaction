package com.example.common.xa.coordinator;

import com.example.common.xa.XaBranchId;
import javax.transaction.xa.XAException;
import javax.transaction.xa.XAResource;
import javax.transaction.xa.Xid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * HTTP 로 연결된 원격 참여자를 JTA 트랜잭션의 XA 리소스로 표현한다.
 *
 * <p>흐름:
 * <ol>
 *   <li>트랜잭션 매니저가 enlist 시 {@link #start} 로 브랜치 Xid 를 알려준다.</li>
 *   <li>애플리케이션이 그 Xid 로 참여자의 업무 API 를 호출한다. 참여자는 작업 후 XA PREPARE 까지 마치고 응답한다.
 *       성공하면 {@link #markPrepared()} 를 호출한다.</li>
 *   <li>트랜잭션 매니저의 {@link #prepare} 는 이미 끝난 투표 결과를 돌려준다. 업무 API 가 성공하지 않았으면
 *       반대표(XA_RBROLLBACK)를 던져 전체를 롤백시킨다.</li>
 *   <li>{@link #commit} / {@link #rollback} 은 참여자의 {@code /xa/commit}, {@code /xa/rollback} 을 호출한다.</li>
 * </ol>
 *
 * <p>트랜잭션마다 새 인스턴스를 만들어 enlist 한다. 복구용 인스턴스(상태 없음)는 {@link #recover} 와
 * commit / rollback 만 사용된다.
 */
public class RemoteXaResource implements XAResource {

    private static final Logger log = LoggerFactory.getLogger(RemoteXaResource.class);

    private final XaParticipantClient client;
    private volatile Xid branchXid;
    private volatile boolean prepared;
    private volatile int transactionTimeout;

    public RemoteXaResource(XaParticipantClient client) {
        this.client = client;
    }

    public String participantName() {
        return client.participantName();
    }

    /**
     * enlist 후 트랜잭션 매니저가 할당한 브랜치 식별자.
     */
    public XaBranchId branchId() {
        Xid xid = branchXid;
        if (xid == null) {
            throw new IllegalStateException("[" + participantName() + "] JTA 트랜잭션에 enlist 되지 않은 리소스입니다.");
        }
        return XaBranchId.from(xid);
    }

    /**
     * 참여자가 업무 작업과 XA PREPARE 를 마쳤음을 기록한다.
     */
    public void markPrepared() {
        this.prepared = true;
    }

    @Override
    public void start(Xid xid, int flags) {
        this.branchXid = xid;
    }

    @Override
    public void end(Xid xid, int flags) {
        // 참여자 쪽 XA END 는 업무 API 처리 중에 이미 수행되었다.
    }

    @Override
    public int prepare(Xid xid) throws XAException {
        if (!prepared) {
            XAException vetoed = new XAException("[" + participantName() + "] 참여자가 prepare 되지 않았습니다.");
            vetoed.errorCode = XAException.XA_RBROLLBACK;
            throw vetoed;
        }
        return XA_OK;
    }

    @Override
    public void commit(Xid xid, boolean onePhase) throws XAException {
        // 참여자는 이미 PREPARE 상태이므로 onePhase 여부와 관계없이 2단계 commit 을 요청한다.
        client.commit(XaBranchId.from(xid));
    }

    @Override
    public void rollback(Xid xid) throws XAException {
        try {
            client.rollback(XaBranchId.from(xid));
        } catch (XAException e) {
            if (e.errorCode != XAException.XAER_NOTA) {
                throw e;
            }
            // 업무 API 단계에서 실패해 참여자가 이미 롤백했거나, 요청이 참여자에 도달하지 못한 경우
            log.debug("[{}] 롤백할 브랜치가 없습니다. xid={}", participantName(), xid);
        }
    }

    @Override
    public Xid[] recover(int flags) throws XAException {
        if ((flags & TMSTARTRSCAN) == 0) {
            return new Xid[0];
        }
        return client.recover().stream().map(XaBranchId::toXid).toArray(Xid[]::new);
    }

    @Override
    public void forget(Xid xid) {
        // 참여자는 heuristic 결정을 내리지 않으므로 잊을 상태가 없다.
    }

    @Override
    public boolean isSameRM(XAResource other) {
        return other instanceof RemoteXaResource remote && remote.participantName().equals(participantName());
    }

    @Override
    public int getTransactionTimeout() {
        return transactionTimeout;
    }

    @Override
    public boolean setTransactionTimeout(int seconds) {
        this.transactionTimeout = seconds;
        return true;
    }
}
