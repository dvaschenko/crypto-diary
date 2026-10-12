package com.company.diary.vault;

import com.company.diary.entity.User;
import com.company.diary.test_support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VaultLockersTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-12T10:00:00Z"));
    private final VaultKeyStore store = new VaultKeyStore(clock);
    private final java.util.List<Object> published = new java.util.ArrayList<>();
    private final VaultLockers lockers = new VaultLockers(store,
            new VaultProperties(Duration.ofMinutes(15), 0, 0, 0), published::add);

    @Test
    void scheduledRunLocksIdleKeys() {
        UUID id = UUID.randomUUID();
        store.put(id, new byte[]{1});
        clock.advance(Duration.ofMinutes(16));
        lockers.lockIdleVaults();
        assertThat(store.contains(id)).isFalse();
        assertThat(published).singleElement().isInstanceOfSatisfying(VaultStateChangedEvent.class,
                e -> assertThat(e.isLocked()).isTrue());
    }

    @Test
    void sessionDestroyLocksUser() {
        User user = new User();
        user.setId(UUID.randomUUID());
        store.put(user.getId(), new byte[]{1});

        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken(user, null)));
        lockers.onSessionDestroyed(new HttpSessionDestroyedEvent(session));

        assertThat(store.contains(user.getId())).isFalse();
    }
}
