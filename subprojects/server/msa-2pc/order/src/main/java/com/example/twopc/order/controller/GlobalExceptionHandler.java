package com.example.twopc.order.controller;

import com.example.common.exception.NotFoundException;
import com.example.common.lock.LockAcquisitionException;
import com.example.twopc.order.controller.dto.ErrorResponse;
import com.example.twopc.order.infrastructure.client.ExternalServiceException;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler(LockAcquisitionException.class)
    public ResponseEntity<ErrorResponse> handleLock(LockAcquisitionException e) {
        return error(HttpStatus.CONFLICT, "LOCK_CONFLICT", "이미 처리 중인 주문입니다.");
    }

    /**
     * 참여자가 1단계(prepare)를 거절하거나 응답하지 않음. JTA 트랜잭션 전체가 롤백되었다.
     * 4xx 면 409, 5xx 면 502, 응답을 받지 못하면 503 으로 응답한다.
     */
    @ExceptionHandler(ExternalServiceException.class)
    public ResponseEntity<ErrorResponse> handleExternal(ExternalServiceException e) {
        log.warn("참여자 prepare 실패, 전체 롤백: {}", e.getMessage());
        String code = e.getService().toUpperCase() + "_FAILED";

        HttpStatus status = e.getDownstreamStatus()
            .map(GlobalExceptionHandler::toOrderStatus)
            .orElse(HttpStatus.SERVICE_UNAVAILABLE);
        return error(status, code, e.getMessage());
    }

    /**
     * 트랜잭션 매니저 수준의 오류 (prepare 단계의 반대표, commit 결정 기록 실패 등).
     */
    @ExceptionHandler(TransactionException.class)
    public ResponseEntity<ErrorResponse> handleTransaction(TransactionException e) {
        log.error("분산 트랜잭션 처리 실패", e);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "TRANSACTION_FAILED", "결제 트랜잭션을 완료하지 못했습니다.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }

    private static HttpStatus toOrderStatus(HttpStatusCode downstream) {
        return downstream.is4xxClientError() ? HttpStatus.CONFLICT : HttpStatus.BAD_GATEWAY;
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(code, message));
    }
}
