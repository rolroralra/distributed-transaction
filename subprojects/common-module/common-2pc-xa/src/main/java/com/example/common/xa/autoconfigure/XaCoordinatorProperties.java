package com.example.common.xa.autoconfigure;

import java.net.URI;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * XA 코디네이터 설정.
 *
 * <pre>{@code
 * twopc:
 *   xa:
 *     coordinator:
 *       enabled: true
 *       participants:
 *         productParticipant:
 *           url: http://localhost:8092
 * }</pre>
 *
 * @param enabled      코디네이터 자동 설정 사용 여부
 * @param participants 참여자 이름 → 참여자 설정. 이름은 {@code XaParticipants.prepare(name, ...)} 와 복구 리소스 식별에 쓰이므로
 *                     바꾸면 기존 트랜잭션 로그로 복구할 수 없다.
 */
@ConfigurationProperties(prefix = "twopc.xa.coordinator")
public record XaCoordinatorProperties(boolean enabled, Map<String, Participant> participants) {

    public XaCoordinatorProperties {
        participants = participants == null ? Map.of() : Map.copyOf(participants);
    }

    /**
     * @param url 참여자 서비스의 base URL. {@code /xa/*} 와 업무 API 가 이 주소에 있다.
     */
    public record Participant(URI url) {

        public Participant {
            Objects.requireNonNull(url, "twopc.xa.coordinator.participants.<이름>.url 은 필수입니다.");
        }
    }
}
