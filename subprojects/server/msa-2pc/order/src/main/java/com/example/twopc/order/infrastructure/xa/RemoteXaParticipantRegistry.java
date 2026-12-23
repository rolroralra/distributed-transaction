package com.example.twopc.order.infrastructure.xa;

import com.atomikos.icatch.config.Configuration;
import com.example.common.xa.coordinator.XaParticipantClient;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;

/**
 * HTTP XA 참여자 목록. 기동 시 Atomikos {@link Configuration} 에 복구 가능한 리소스로 등록한다.
 */
@Slf4j
public class RemoteXaParticipantRegistry {

    private final Map<String, XaParticipantClient> clients;

    public RemoteXaParticipantRegistry(List<XaParticipantClient> clients) {
        this.clients = clients.stream()
            .collect(Collectors.toUnmodifiableMap(XaParticipantClient::participantName, Function.identity()));
    }

    public XaParticipantClient client(String participantName) {
        XaParticipantClient client = clients.get(participantName);
        if (client == null) {
            throw new IllegalArgumentException("등록되지 않은 XA 참여자입니다: " + participantName);
        }
        return client;
    }

    public void register() {
        clients.values().forEach(client -> {
            Configuration.addResource(new RemoteXaTransactionalResource(client));
            log.info("HTTP XA 참여자 등록: {}", client.participantName());
        });
    }

    public void unregister() {
        clients.keySet().forEach(Configuration::removeResource);
    }
}
