package com.company.diary.vault;

import com.company.diary.entity.User;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.UiEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Forwards vault state changes to the affected user's open browser tabs.
 */
@Component
public class VaultUiBridge {

    private final UiEventPublisher uiEventPublisher;
    private final UnconstrainedDataManager dataManager;
    private final SystemAuthenticator systemAuthenticator;

    public VaultUiBridge(final UiEventPublisher uiEventPublisher, final UnconstrainedDataManager dataManager,
                         final SystemAuthenticator systemAuthenticator) {
        this.uiEventPublisher = uiEventPublisher;
        this.dataManager = dataManager;
        this.systemAuthenticator = systemAuthenticator;
    }

    @EventListener
    public void onVaultStateChanged(final VaultStateChangedEvent event) {
        String username = systemAuthenticator.withSystem(() -> dataManager.load(User.class)
                .id(event.getUserId()).optional().map(User::getUsername).orElse(null));
        if (username != null) {
            uiEventPublisher.publishEventForUsers(
                    new VaultUiEvent(this, event.getUserId(), event.isLocked(), event.isErased()), List.of(username));
        }
    }
}
