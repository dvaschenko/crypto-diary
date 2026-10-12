package com.company.diary.vault;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unlocked data keys, per user, in memory only. Keys are wiped on removal;
 * the JVM may still hold copies elsewhere, see README.
 */
@Component
public class VaultKeyStore {

    private record Slot(byte[] key, Instant lastUsed) {
    }

    private final Map<UUID, Slot> slots = new ConcurrentHashMap<>();
    private final Clock clock;

    public VaultKeyStore(final Clock clock) {
        this.clock = clock;
    }

    public void put(final UUID userId, final byte[] key) {
        Slot old = slots.put(userId, new Slot(key.clone(), clock.instant()));
        if (old != null) {
            Arrays.fill(old.key(), (byte) 0);
        }
    }

    public Optional<byte[]> get(final UUID userId) {
        Slot slot = slots.computeIfPresent(userId, (id, s) -> new Slot(s.key(), clock.instant()));
        return slot == null ? Optional.empty() : Optional.of(slot.key().clone());
    }

    public void touch(final UUID userId) {
        slots.computeIfPresent(userId, (id, s) -> new Slot(s.key(), clock.instant()));
    }

    public boolean contains(final UUID userId) {
        return slots.containsKey(userId);
    }

    public void remove(final UUID userId) {
        Slot slot = slots.remove(userId);
        if (slot != null) {
            Arrays.fill(slot.key(), (byte) 0);
        }
    }

    public void lockIdle(final Duration timeout) {
        Instant threshold = clock.instant().minus(timeout);
        slots.forEach((userId, slot) -> {
            if (slot.lastUsed().isBefore(threshold)) {
                remove(userId);
            }
        });
    }
}
