package com.company.diary.listener;

import com.company.diary.entity.Entry;
import com.company.diary.entity.User;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class EntryOwnerListenerTest {

    static final String PREFIX = "owner-test-";

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    @Test
    void ownerSetOnCreateAndCannotChange() {
        User alice = users.create(PREFIX + "alice");
        User bob = users.create(PREFIX + "bob");
        Entry saved = authenticator.withUser(alice.getUsername(), () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            return dataManager.save(e);
        });
        assertThat(saved.getOwner().getId()).isEqualTo(alice.getId());

        saved.setOwner(bob);
        assertThatThrownBy(() -> authenticator.withUser(alice.getUsername(), () -> dataManager.save(saved)))
                .hasStackTraceContaining("Entry owner cannot be changed");
        assertThat(jdbc.queryForObject("select OWNER_ID from ENTRY where ID = ?", java.util.UUID.class,
                saved.getId())).isEqualTo(alice.getId());
    }
}
