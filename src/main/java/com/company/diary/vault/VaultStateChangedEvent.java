package com.company.diary.vault;

import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/**
 * A user's vault was opened or closed (by the user, on idle, or when the session ended).
 */
public class VaultStateChangedEvent extends ApplicationEvent {

    private final UUID userId;
    private final boolean locked;

    public VaultStateChangedEvent(final Object source, final UUID userId, final boolean locked) {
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
