package com.example.common.xa.participant;

import com.example.common.xa.XaBranchId;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import javax.sql.XAConnection;
import javax.sql.XADataSource;
import javax.transaction.xa.XAException;
import javax.transaction.xa.XAResource;
import javax.transaction.xa.Xid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * 코디네이터가 정한 Xid 로 자기 DB 에 XA 브랜치를 열고, 작업 후 PREPARE 까지 수행한다.
 *
 * <p>MySQL 은 PREPARE 된 XA 트랜잭션이 커넥션 종료 후에도 유지되고 다른 커넥션에서 COMMIT / ROLLBACK 할 수 있다.
 * 따라서 prepare 요청과 commit / rollback 요청이 서로 다른 HTTP 요청(다른 커넥션)이어도 된다.
 *
 * <p>작업 중 예외가 나면 브랜치를 즉시 롤백하고 예외를 그대로 던진다. 이 경우 코디네이터가 보내는 rollback 은
 * 존재하지 않는 브랜치에 대한 요청이 된다(XAER_NOTA).
 */
public class XaBranchExecutor {

    private static final Logger log = LoggerFactory.getLogger(XaBranchExecutor.class);

    private final XADataSource xaDataSource;

    public XaBranchExecutor(XADataSource xaDataSource) {
        this.xaDataSource = xaDataSource;
    }

    /**
     * XA START → work → XA END → XA PREPARE.
     *
     * @param work 브랜치 커넥션에 바인딩된 JdbcTemplate 으로 수행할 작업
     * @return work 의 결과
     */
    public <T> T executeAndPrepare(XaBranchId branchId, Function<JdbcTemplate, T> work) {
        Xid xid = branchId.toXid();
        XAConnection xaConnection = open();
        try {
            XAResource xaResource = xaConnection.getXAResource();
            xaResource.start(xid, XAResource.TMNOFLAGS);

            T result;
            try {
                Connection connection = xaConnection.getConnection();
                result = work.apply(new JdbcTemplate(new SingleConnectionDataSource(connection, true)));
            } catch (RuntimeException e) {
                rollbackFailedBranch(xaResource, xid);
                throw e;
            }

            xaResource.end(xid, XAResource.TMSUCCESS);
            xaResource.prepare(xid);
            log.info("XA 브랜치 prepare 완료. xid={}", xid);
            return result;
        } catch (XAException e) {
            throw new XaParticipantException("XA 브랜치 prepare 실패. xid=" + xid, e);
        } catch (SQLException e) {
            throw new XaParticipantException("XA 브랜치 커넥션 오류. xid=" + xid, e);
        } finally {
            close(xaConnection);
        }
    }

    public void commit(XaBranchId branchId) {
        Xid xid = branchId.toXid();
        withXaResource("commit", xid, xaResource -> xaResource.commit(xid, false));
        log.info("XA 브랜치 commit 완료. xid={}", xid);
    }

    public void rollback(XaBranchId branchId) {
        Xid xid = branchId.toXid();
        withXaResource("rollback", xid, xaResource -> xaResource.rollback(xid));
        log.info("XA 브랜치 rollback 완료. xid={}", xid);
    }

    /**
     * PREPARE 상태로 남아 있는 브랜치 목록. 코디네이터가 장애 복구 시 사용한다.
     *
     * <p>MySQL 의 XA RECOVER 는 서버 전체의 PREPARE 브랜치를 반환한다. 다른 리소스의 브랜치는 코디네이터
     * (Atomikos)가 branch qualifier 로 걸러낸다.
     */
    public List<XaBranchId> recover() {
        XAConnection xaConnection = open();
        try {
            Xid[] xids = xaConnection.getXAResource().recover(XAResource.TMSTARTRSCAN | XAResource.TMENDRSCAN);
            return Arrays.stream(xids).map(XaBranchId::from).toList();
        } catch (XAException e) {
            throw new XaParticipantException("XA recover 실패", e);
        } catch (SQLException e) {
            throw new XaParticipantException("XA recover 커넥션 오류", e);
        } finally {
            close(xaConnection);
        }
    }

    private void withXaResource(String command, Xid xid, XaCommand action) {
        XAConnection xaConnection = open();
        try {
            action.execute(xaConnection.getXAResource());
        } catch (XAException e) {
            throw new XaParticipantException("XA " + command + " 실패. xid=" + xid, e);
        } catch (SQLException e) {
            throw new XaParticipantException("XA " + command + " 커넥션 오류. xid=" + xid, e);
        } finally {
            close(xaConnection);
        }
    }

    private void rollbackFailedBranch(XAResource xaResource, Xid xid) {
        try {
            xaResource.end(xid, XAResource.TMFAIL);
        } catch (XAException e) {
            log.debug("XA END(TMFAIL) 실패. xid={}, xaErrorCode={}", xid, e.errorCode);
        }
        try {
            xaResource.rollback(xid);
            log.info("작업 실패로 XA 브랜치 rollback. xid={}", xid);
        } catch (XAException e) {
            log.warn("작업 실패 후 XA 브랜치 rollback 실패. xid={}, xaErrorCode={}", xid, e.errorCode, e);
        }
    }

    private XAConnection open() {
        try {
            return xaDataSource.getXAConnection();
        } catch (SQLException e) {
            throw new XaParticipantException("XA 커넥션을 얻지 못했습니다.", e);
        }
    }

    private static void close(XAConnection xaConnection) {
        try {
            xaConnection.close();
        } catch (SQLException e) {
            log.warn("XA 커넥션 종료 실패", e);
        }
    }

    @FunctionalInterface
    private interface XaCommand {

        void execute(XAResource xaResource) throws XAException;
    }
}
