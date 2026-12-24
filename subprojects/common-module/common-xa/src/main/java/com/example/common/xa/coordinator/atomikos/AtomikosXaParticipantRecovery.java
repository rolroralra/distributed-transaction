package com.example.common.xa.coordinator.atomikos;

import com.atomikos.icatch.config.Configuration;
import com.example.common.xa.coordinator.XaParticipantClient;
import com.example.common.xa.coordinator.XaParticipantRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * HTTP XA 참여자를 Atomikos 에 복구 가능한 리소스로 등록한다. Atomikos 코어 서비스가 기동된 뒤에 호출해야 한다.
 */
@Slf4j
@RequiredArgsConstructor
public class AtomikosXaParticipantRecovery {

    private final XaParticipantRegistry registry;

    public void register() {
        for (XaParticipantClient client : registry.clients()) {
            Configuration.addResource(new RemoteXaTransactionalResource(client));
            log.info("HTTP XA 참여자 등록: {}", client.participantName());
        }
    }

    public void unregister() {
        registry.clients().forEach(client -> Configuration.removeResource(client.participantName()));
    }
}
