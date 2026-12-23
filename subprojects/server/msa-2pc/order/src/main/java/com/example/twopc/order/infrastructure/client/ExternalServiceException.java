package com.example.twopc.order.infrastructure.client;

import java.util.Optional;
import org.springframework.http.HttpStatusCode;

/**
 * 외부 서비스 호출 실패.
 * downstreamStatus 가 비어 있으면 응답을 받지 못한 경우(연결 실패, 타임아웃)다.
 */
public class ExternalServiceException extends RuntimeException {

    private final String service;
    private final HttpStatusCode downstreamStatus;

    public ExternalServiceException(String service, HttpStatusCode downstreamStatus, String message,
        Throwable cause) {
        super("[" + service + "] " + message, cause);
        this.service = service;
        this.downstreamStatus = downstreamStatus;
    }

    public String getService() {
        return service;
    }

    public Optional<HttpStatusCode> getDownstreamStatus() {
        return Optional.ofNullable(downstreamStatus);
    }
}
