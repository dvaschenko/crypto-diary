package com.company.diary.vault;

import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/**
 * {@link VaultStateChangedEvent} delivered to the user's open UIs.
 */
public class VaultUiEvent extends ApplicationEvent {

    private final UUID userId;
    private final boolean locked;
    private final boolean erased;

    public VaultUiEvent(final Object source, final UUID userId, final boolean locked) {
        this(source, userId, locked, false);
    }

    /** {@code erased}: the diary was erased (by the user, panic or the dead man's switch), not just hidden. */
    public VaultUiEvent(final Object source, final UUID userId, final boolean locked, final boolean erased) {
        super(source);
        this.userId = userId;
        this.locked = locked;
        this.erased = erased;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isLocked() {
        return locked;
    }

    public boolean isErased() {
        return erased;
    }
}
