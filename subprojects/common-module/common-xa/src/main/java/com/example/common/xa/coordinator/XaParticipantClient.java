package com.example.common.xa.coordinator;

import com.example.common.xa.XaBranchId;
import java.util.List;
import javax.transaction.xa.XAException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * 참여자 서비스의 2단계 / 복구 API({@code /xa/commit}, {@code /xa/rollback}, {@code /xa/recover}) 클라이언트.
 * HTTP 실패를 코디네이터가 이해하는 {@link XAException} 으로 변환한다.
 */
public class XaParticipantClient {

    private static final ParameterizedTypeReference<List<XaBranchId>> BRANCH_LIST = new ParameterizedTypeReference<>() {
    };

    private final String participantName;
    private final RestClient restClient;

    public XaParticipantClient(String participantName, RestClient restClient) {
        this.participantName = participantName;
        this.restClient = restClient;
    }

    public String participantName() {
        return participantName;
    }

    public void commit(XaBranchId branchId) throws XAException {
        post("/xa/commit", branchId);
    }

    public void rollback(XaBranchId branchId) throws XAException {
        post("/xa/rollback", branchId);
    }

    public List<XaBranchId> recover() throws XAException {
        try {
            List<XaBranchId> branches = restClient.get().uri("/xa/recover").retrieve().body(BRANCH_LIST);
            return branches == null ? List.of() : branches;
        } catch (RestClientResponseException | ResourceAccessException e) {
            throw xaException(XAException.XAER_RMFAIL, "recover", e);
        }
    }

    private void post(String uri, XaBranchId branchId) throws XAException {
        try {
            restClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body(branchId)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException e) {
            int errorCode = e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)
                ? XAException.XAER_NOTA
                : XAException.XAER_RMFAIL;
            throw xaException(errorCode, uri, e);
        } catch (ResourceAccessException e) {
            // 응답을 받지 못함: 참여자 상태를 알 수 없으므로 코디네이터가 나중에 재시도하도록 RMFAIL 로 알린다.
            throw xaException(XAException.XAER_RMFAIL, uri, e);
        }
    }

    private XAException xaException(int errorCode, String command, Exception cause) {
        XAException exception = new XAException("[" + participantName + "] " + command + " 실패: " + cause.getMessage());
        exception.errorCode = errorCode;
        exception.initCause(cause);
        return exception;
    }
}
