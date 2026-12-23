package com.example.common.xa.participant;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * XA 명령 실패를 HTTP 응답으로 변환한다. 코디네이터는 상태 코드로 XA 에러를 복원한다.
 *
 * <ul>
 *   <li>404 {@code XA_UNKNOWN_BRANCH}: 브랜치가 없음 (XAER_NOTA)</li>
 *   <li>503 {@code XA_FAILED}: 그 외 XA / 커넥션 오류. 코디네이터가 나중에 재시도한다.</li>
 * </ul>
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class XaParticipantExceptionHandler {

    public static final String UNKNOWN_BRANCH = "XA_UNKNOWN_BRANCH";
    public static final String XA_FAILED = "XA_FAILED";

    private static final Logger log = LoggerFactory.getLogger(XaParticipantExceptionHandler.class);

    @ExceptionHandler(XaParticipantException.class)
    public ResponseEntity<Map<String, String>> handle(XaParticipantException e) {
        if (e.isUnknownBranch()) {
            log.info("존재하지 않는 XA 브랜치 요청: {}", e.getMessage());
            return body(HttpStatus.NOT_FOUND, UNKNOWN_BRANCH, e.getMessage());
        }
        log.error("XA 명령 실패", e);
        return body(HttpStatus.SERVICE_UNAVAILABLE, XA_FAILED, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> body(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of("code", code, "message", message));
    }
}
