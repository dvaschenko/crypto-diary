package com.company.diary.vault;

import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/**
 * {@link VaultStateChangedEvent} delivered to the user's open UIs.
 */
public class VaultUiEvent extends ApplicationEvent {

    private final UUID userId;
    private final boolean locked;

    public VaultUiEvent(final Object source, final UUID userId, final boolean locked) {
        super(source);
        this.userId = userId;
        this.locked = locked;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isLocked() {
        return locked;
    }
}
