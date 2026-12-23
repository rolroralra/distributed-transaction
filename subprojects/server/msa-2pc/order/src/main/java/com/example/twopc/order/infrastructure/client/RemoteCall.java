package com.example.twopc.order.infrastructure.client;

import com.example.twopc.order.infrastructure.client.dto.RemoteErrorResponse;
import java.util.function.Supplier;
import lombok.NoArgsConstructor;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

/**
 * RestClient 예외를 {@link ExternalServiceException} 으로 변환한다.
 */
@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
final class RemoteCall {

    static <T> T execute(String service, Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException e) {
            throw new ExternalServiceException(service, e.getStatusCode(), extractMessage(e), e);
        } catch (ResourceAccessException e) {
            throw new ExternalServiceException(service, null, "서비스에 연결할 수 없습니다.", e);
        }
    }

    static void run(String service, Runnable call) {
        execute(service, () -> {
            call.run();
            return null;
        });
    }

    private static String extractMessage(RestClientResponseException e) {
        try {
            RemoteErrorResponse body = e.getResponseBodyAs(RemoteErrorResponse.class);
            if (body != null && body.message() != null) {
                return body.message();
            }
        } catch (RuntimeException ignored) {
            // JSON 이 아닌 응답 본문이면 상태 코드 메시지를 사용한다.
        }
        return e.getStatusText();
    }
}
