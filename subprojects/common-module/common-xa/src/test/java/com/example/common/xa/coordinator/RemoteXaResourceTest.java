package com.example.common.xa.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.common.xa.XaBranchId;
import java.util.List;
import javax.transaction.xa.XAException;
import javax.transaction.xa.XAResource;
import javax.transaction.xa.Xid;
import org.junit.jupiter.api.Test;

class RemoteXaResourceTest {

    private static final XaBranchId BRANCH = new XaBranchId(1, "0a0b", "0c0d");

    private final XaParticipantClient client = mock(XaParticipantClient.class);
    private final RemoteXaResource resource = new RemoteXaResource(client);

    RemoteXaResourceTest() {
        when(client.participantName()).thenReturn("product");
    }

    private static XAException xaException(int errorCode) {
        XAException e = new XAException("test");
        e.errorCode = errorCode;
        return e;
    }

    @Test
    void start_로_받은_Xid_가_브랜치_식별자가_된다() {
        resource.start(BRANCH.toXid(), XAResource.TMNOFLAGS);

        assertThat(resource.branchId()).isEqualTo(BRANCH);
    }

    @Test
    void enlist_되기_전에는_브랜치_식별자를_조회할_수_없다() {
        assertThatThrownBy(resource::branchId).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 참여자가_prepare_를_마쳤으면_찬성표를_던진다() throws XAException {
        resource.markPrepared();

        assertThat(resource.prepare(BRANCH.toXid())).isEqualTo(XAResource.XA_OK);
    }

    @Test
    void 참여자가_prepare_하지_않았으면_반대표를_던진다() {
        assertThatThrownBy(() -> resource.prepare(BRANCH.toXid()))
            .isInstanceOfSatisfying(XAException.class,
                e -> assertThat(e.errorCode).isEqualTo(XAException.XA_RBROLLBACK));
    }

    @Test
    void onePhase_여도_참여자에_commit_을_요청한다() throws XAException {
        resource.commit(BRANCH.toXid(), true);

        verify(client).commit(BRANCH);
    }

    @Test
    void 롤백할_브랜치가_없으면_무시한다() throws XAException {
        doThrow(xaException(XAException.XAER_NOTA)).when(client).rollback(BRANCH);

        resource.rollback(BRANCH.toXid());

        verify(client).rollback(BRANCH);
    }

    @Test
    void 참여자_장애로_롤백하지_못하면_예외를_전파한다() throws XAException {
        doThrow(xaException(XAException.XAER_RMFAIL)).when(client).rollback(BRANCH);

        assertThatThrownBy(() -> resource.rollback(BRANCH.toXid()))
            .isInstanceOfSatisfying(XAException.class,
                e -> assertThat(e.errorCode).isEqualTo(XAException.XAER_RMFAIL));
    }

    @Test
    void recover_는_스캔_시작_시에만_참여자에_조회한다() throws XAException {
        when(client.recover()).thenReturn(List.of(BRANCH));

        Xid[] started = resource.recover(XAResource.TMSTARTRSCAN);
        Xid[] continued = resource.recover(XAResource.TMNOFLAGS);

        assertThat(started).containsExactly(BRANCH.toXid());
        assertThat(continued).isEmpty();
        verify(client).recover();
    }

    @Test
    void 같은_참여자의_리소스끼리만_같은_RM_이다() throws XAException {
        XaParticipantClient pointClient = mock(XaParticipantClient.class);
        when(pointClient.participantName()).thenReturn("point");

        assertThat(resource.isSameRM(new RemoteXaResource(client))).isTrue();
        assertThat(resource.isSameRM(new RemoteXaResource(pointClient))).isFalse();
        verify(pointClient, never()).recover();
    }
}
