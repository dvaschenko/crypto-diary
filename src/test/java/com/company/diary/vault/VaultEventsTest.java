package com.company.diary.vault;

import com.company.diary.entity.UserVault;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
class VaultEventsTest {

    static final String PREFIX = "events-test-";

    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    ApplicationEvents events;

    @AfterEach
    void tearDown() {
        authenticator.runWithSystem(() -> dataManager.load(UserVault.class)
                .query("e.user.username like ?1", PREFIX + "%").list()
                .forEach(dataManager::remove));
        users.removeAll(PREFIX);
    }

    @Test
    void unlockAndLockPublishStateChanges() {
        users.create(PREFIX + "u");
        authenticator.withUser(PREFIX + "u", () -> {
            vaultService.setup("pw".toCharArray());
            vaultService.lock();
            vaultService.unlock("pw".toCharArray());
            vaultService.lock();
            return null;
        });
        assertThat(events.stream(VaultStateChangedEvent.class).map(VaultStateChangedEvent::isLocked))
                .containsExactly(false, true, false, true);
    }
}
