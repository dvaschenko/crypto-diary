package com.company.diary.vault;

import com.company.diary.test_support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VaultKeyStoreTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-12T10:00:00Z"));
    private final VaultKeyStore store = new VaultKeyStore(clock);
    private final UUID user = UUID.randomUUID();

    @Test
    void locksAfterIdleTimeout() {
        store.put(user, new byte[]{1, 2, 3});
        clock.advance(Duration.ofMinutes(14));
        store.lockIdle(Duration.ofMinutes(15));
        assertThat(store.contains(user)).isTrue();

        clock.advance(Duration.ofMinutes(2));
        store.lockIdle(Duration.ofMinutes(15));
        assertThat(store.contains(user)).isFalse();
    }

    @Test
    void useExtendsActivity() {
        store.put(user, new byte[]{1});
        clock.advance(Duration.ofMinutes(10));
        store.get(user);
        clock.advance(Duration.ofMinutes(10));
        store.lockIdle(Duration.ofMinutes(15));
        assertThat(store.contains(user)).isTrue();
    }

    @Test
    void removeWipesStoredKey() {
        byte[] key = {9, 9, 9};
        store.put(user, key);
        byte[] copy = store.get(user).orElseThrow();
        store.remove(user);
        assertThat(store.get(user)).isEmpty();
        assertThat(copy).containsExactly(9, 9, 9); // callers own their copies
    }
}
