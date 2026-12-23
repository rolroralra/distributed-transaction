package com.example.order.controller;

import com.example.common.exception.NotFoundException;
import com.example.common.lock.LockAcquisitionException;
import com.example.order.controller.dto.ErrorResponse;
import com.example.order.infrastructure.client.ExternalServiceException;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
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
     * 외부 서비스가 4xx 로 거절하면 409, 5xx 면 502, 응답을 받지 못하면 503 으로 응답한다.
     */
    @ExceptionHandler(ExternalServiceException.class)
    public ResponseEntity<ErrorResponse> handleExternal(ExternalServiceException e) {
        log.warn("외부 서비스 호출 실패: {}", e.getMessage(), e);
        String code = e.getService().toUpperCase() + "_FAILED";

        HttpStatus status = e.getDownstreamStatus()
            .map(GlobalExceptionHandler::toOrderStatus)
            .orElse(HttpStatus.SERVICE_UNAVAILABLE);
        return error(status, code, e.getMessage());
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
