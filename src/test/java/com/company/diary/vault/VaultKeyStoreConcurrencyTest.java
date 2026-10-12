package com.company.diary.vault;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class VaultKeyStoreConcurrencyTest {

    @Test
    void readerNeverSeesWipedKey() throws InterruptedException {
        VaultKeyStore store = new VaultKeyStore(Clock.systemUTC());
        UUID user = UUID.randomUUID();
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 7);
        AtomicBoolean stop = new AtomicBoolean();
        AtomicInteger zeroed = new AtomicInteger();

        Thread writer = new Thread(() -> {
            while (!stop.get()) {
                store.put(user, key);
                store.remove(user);
            }
        });
        Thread reader = new Thread(() -> {
            while (!stop.get()) {
                store.get(user).ifPresent(k -> {
                    for (byte b : k) {
                        if (b != 7) {
                            zeroed.incrementAndGet();
                            return;
                        }
                    }
                });
            }
        });
        writer.start();
        reader.start();
        Thread.sleep(2000);
        stop.set(true);
        writer.join();
        reader.join();

        assertThat(zeroed.get()).isZero();
    }
}
