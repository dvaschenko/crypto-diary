package com.company.diary.vault;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
        byte[] copy = key.clone();
        slots.compute(userId, (id, old) -> {
            if (old != null) {
                wipe(old);
            }
            return new Slot(copy, clock.instant());
        });
    }

    /** Returns a copy of the key, taken atomically with respect to wiping. */
    public Optional<byte[]> get(final UUID userId) {
        byte[][] copy = new byte[1][];
        slots.computeIfPresent(userId, (id, s) -> {
            copy[0] = s.key().clone();
            return new Slot(s.key(), clock.instant());
        });
        return Optional.ofNullable(copy[0]);
    }

    public void touch(final UUID userId) {
        slots.computeIfPresent(userId, (id, s) -> new Slot(s.key(), clock.instant()));
    }

    public boolean contains(final UUID userId) {
        return slots.containsKey(userId);
    }

    /** Wipes and removes the key; returns whether there was one. */
    public boolean remove(final UUID userId) {
        boolean[] removed = new boolean[1];
        slots.computeIfPresent(userId, (id, s) -> {
            wipe(s);
            removed[0] = true;
            return null;
        });
        return removed[0];
    }

    /** Removes keys idle longer than {@code timeout}; returns the users whose vault got locked. */
    public Set<UUID> lockIdle(final Duration timeout) {
        Instant threshold = clock.instant().minus(timeout);
        Set<UUID> locked = new HashSet<>();
        for (UUID userId : slots.keySet()) {
            slots.computeIfPresent(userId, (id, s) -> {
                if (s.lastUsed().isBefore(threshold)) {
                    wipe(s);
                    locked.add(id);
                    return null;
                }
                return s;
            });
        }
        return locked;
    }

    private static void wipe(final Slot slot) {
        Arrays.fill(slot.key(), (byte) 0);
    }
}
