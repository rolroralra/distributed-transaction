package com.example.twopc.order.infrastructure.client.dto;

/**
 * product / point 서비스의 에러 응답 본문.
 */
public record RemoteErrorResponse(String code, String message) {

}
