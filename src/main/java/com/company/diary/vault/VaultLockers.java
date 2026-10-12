package com.company.diary.vault;

import com.company.diary.entity.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;
import org.springframework.stereotype.Component;

/**
 * Locks vaults on inactivity and when the user's HTTP session ends.
 */
@Component
public class VaultLockers {

    private final VaultKeyStore keyStore;
    private final VaultProperties properties;
    private final ApplicationEventPublisher events;

    public VaultLockers(final VaultKeyStore keyStore, final VaultProperties properties,
                        final ApplicationEventPublisher events) {
        this.keyStore = keyStore;
        this.properties = properties;
        this.events = events;
    }

    @Scheduled(fixedDelay = 60_000)
    public void lockIdleVaults() {
        keyStore.lockIdle(properties.idleTimeout())
                .forEach(userId -> events.publishEvent(new VaultStateChangedEvent(this, userId, true)));
    }

    @EventListener
    public void onSessionDestroyed(final HttpSessionDestroyedEvent event) {
        for (SecurityContext context : event.getSecurityContexts()) {
            if (context.getAuthentication() != null
                    && context.getAuthentication().getPrincipal() instanceof User user) {
                if (keyStore.remove(user.getId())) {
                    events.publishEvent(new VaultStateChangedEvent(this, user.getId(), true));
                }
            }
        }
    }
}
