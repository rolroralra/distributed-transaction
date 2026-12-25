package com.example.common.xa.coordinator;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 코디네이터가 사용하는 HTTP XA 참여자 목록. 참여자 이름으로 {@link XaParticipantClient} 를 찾는다.
 */
public class XaParticipantRegistry {

    private final Map<String, XaParticipantClient> clients;

    public XaParticipantRegistry(List<XaParticipantClient> clients) {
        if (clients == null || clients.isEmpty()) {
            throw new IllegalArgumentException(
                "XA 참여자가 없습니다. twopc.xa.coordinator.participants.<이름>.url 을 설정하세요.");
        }
        this.clients = clients.stream()
            .collect(Collectors.toUnmodifiableMap(XaParticipantClient::participantName, Function.identity()));
    }

    public XaParticipantClient client(String participantName) {
        XaParticipantClient client = clients.get(participantName);
        if (client == null) {
            throw new IllegalArgumentException(
                "등록되지 않은 XA 참여자입니다: " + participantName + " (등록된 참여자: " + clients.keySet() + ")");
        }
        return client;
    }

    public Collection<XaParticipantClient> clients() {
        return clients.values();
    }
}
