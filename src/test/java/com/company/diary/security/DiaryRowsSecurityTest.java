package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
import io.jmix.core.UnconstrainedDataManager;
import com.company.diary.entity.User;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class DiaryRowsSecurityTest {

    static final String PREFIX = "rows-test-";

    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UnconstrainedDataManager unconstrained;

    UUID aliceEntryId;

    @BeforeEach
    void setUp() {
        users.create(PREFIX + "alice", DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(PREFIX + "bob", DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(PREFIX + "admin", UserAdminRole.CODE);
        aliceEntryId = authenticator.withUser(PREFIX + "alice", () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setTitle("alice private");
            Block b = dataManager.create(Block.class);
            b.setEntry(e);
            b.setPosition(0);
            b.getContent().setPlain("alice text");
            dataManager.save(e, b);
            return e.getId();
        });
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    @Test
    void ownerSeesOwnEntry() {
        assertThat(authenticator.withUser(PREFIX + "alice",
                () -> dataManager.load(Entry.class).id(aliceEntryId).optional())).isPresent();
    }

    @Test
    void otherUserSeesNothing() {
        authenticator.withUser(PREFIX + "bob", () -> {
            assertThat(dataManager.load(Entry.class).id(aliceEntryId).optional()).isEmpty();
            assertThat(dataManager.load(Block.class).query("e.entry.id = ?1", aliceEntryId).list()).isEmpty();
            return null;
        });
    }

    @Test
    void userAdminCannotReadEntries() {
        authenticator.withUser(PREFIX + "admin", () -> {
            // Jmix 3 DataManager returns nothing (no exception) without the entity read permission
            assertThat(dataManager.load(Entry.class).all().list()).isEmpty();
            assertThat(dataManager.load(Block.class).all().list()).isEmpty();
            return null;
        });
    }

    private Entry aliceEntry() {
        return authenticator.withSystem(() -> unconstrained.load(Entry.class).id(aliceEntryId).one());
    }

    private Block aliceBlock() {
        return authenticator.withSystem(() ->
                unconstrained.load(Block.class).query("e.entry.id = ?1", aliceEntryId).one());
    }

    @Test
    void otherUserCannotUpdateForeignEntry() {
        Entry foreign = aliceEntry();
        foreign.setTitle("hacked");
        assertThatThrownBy(() -> authenticator.withUser(PREFIX + "bob", () -> dataManager.save(foreign)));
        assertThat(jdbc.queryForObject("select TITLE from ENTRY where ID = ?", String.class, aliceEntryId))
                .isEqualTo("alice private");
    }

    @Test
    void otherUserCannotUpdateOrDeleteForeignBlock() {
        Block foreign = aliceBlock();
        foreign.getContent().setPlain("hacked");
        assertThatThrownBy(() -> authenticator.withUser(PREFIX + "bob", () -> dataManager.save(foreign)));
        assertThatThrownBy(() -> authenticator.withUser(PREFIX + "bob", () -> {
            dataManager.remove(aliceBlock());
            return null;
        }));
        assertThat(jdbc.queryForObject("select CONTENT_PLAIN from BLOCK where ENTRY_ID = ?", String.class,
                aliceEntryId)).isEqualTo("alice text");
    }

    @Test
    void otherUserCannotAddBlockToForeignEntry() {
        Entry foreign = aliceEntry();
        assertThatThrownBy(() -> authenticator.withUser(PREFIX + "bob", () -> {
            Block b = dataManager.create(Block.class);
            b.setEntry(foreign);
            b.setPosition(1);
            b.getContent().setPlain("injected");
            return dataManager.save(b);
        }));
        assertThat(jdbc.queryForObject("select count(*) from BLOCK where ENTRY_ID = ?", Integer.class,
                aliceEntryId)).isEqualTo(1);
    }

    @Test
    void cannotCreateEntryOwnedBySomeoneElse() {
        User alice = authenticator.withSystem(() -> unconstrained.load(User.class)
                .query("e.username = ?1", PREFIX + "alice").one());
        assertThatThrownBy(() -> authenticator.withUser(PREFIX + "bob", () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setTitle("planted");
            e.setOwner(alice);
            return dataManager.save(e);
        }));
        assertThat(jdbc.queryForObject("select count(*) from ENTRY where TITLE = 'planted'", Integer.class)).isZero();
    }
}
