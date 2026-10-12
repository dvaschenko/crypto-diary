package com.company.diary.security;

import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.UnconstrainedDataManager;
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
class PracticeSecurityTest {

    static final String PREFIX = "tpl-sec-";

    @Autowired
    DataManager dataManager;
    @Autowired
    UnconstrainedDataManager unconstrained;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String alice = PREFIX + "alice";
    String bob = PREFIX + "bob";

    @BeforeEach
    void setUp() {
        users.create(alice, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(bob, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in (select ID from USER_ where USERNAME like ?)",
                PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private UUID template(String user, String name, boolean shared) {
        return authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName(name);
            t.setShared(shared);
            t.setRowCount(2);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("col");
            dataManager.save(t, c);
            return t.getId();
        });
    }

    private boolean visible(String user, UUID templateId) {
        return authenticator.withUser(user, () ->
                dataManager.load(PracticeTemplate.class).id(templateId).optional().isPresent());
    }

    @Test
    void ownerIsSetOnCreate() {
        UUID id = template(alice, "mine", false);
        UUID owner = jdbc.queryForObject("select OWNER_ID from PRACTICE_TEMPLATE where ID = ?", UUID.class, id);
        UUID aliceId = jdbc.queryForObject("select ID from USER_ where USERNAME = ?", UUID.class, alice);
        assertThat(owner).isEqualTo(aliceId);
    }

    @Test
    void privateHiddenSharedAndBuiltInVisible() {
        UUID priv = template(alice, "private", false);
        UUID shared = template(alice, "shared", true);
        assertThat(visible(bob, priv)).isFalse();
        assertThat(visible(bob, shared)).isTrue();
        assertThat(authenticator.withUser(bob, () -> dataManager.load(PracticeTemplate.class)
                .query("e.builtIn = true").list())).hasSize(4);
    }

    @Test
    void otherUserCannotEditOrDeleteSharedTemplate() {
        UUID shared = template(alice, "shared", true);
        PracticeTemplate t = authenticator.withSystem(() -> unconstrained.load(PracticeTemplate.class).id(shared)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one());
        t.setName("hacked");
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> dataManager.save(t)));
        PracticeColumn col = t.getColumns().get(0);
        col.setTitle("hacked");
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> dataManager.save(col)));
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> {
            dataManager.remove(t);
            return null;
        }));
        assertThat(jdbc.queryForObject("select NAME from PRACTICE_TEMPLATE where ID = ?", String.class, shared))
                .isEqualTo("shared");
        assertThat(jdbc.queryForObject("select TITLE from PRACTICE_COLUMN where TEMPLATE_ID = ?", String.class,
                shared)).isEqualTo("col");
    }

    @Test
    void nobodyEditsBuiltIn() {
        PracticeTemplate warmup = authenticator.withSystem(() -> unconstrained.load(PracticeTemplate.class)
                .query("e.code = 'warmup'").one());
        warmup.setRowCount(1);
        assertThatThrownBy(() -> authenticator.withUser(alice, () -> dataManager.save(warmup)));
        assertThat(jdbc.queryForObject("select ROW_COUNT from PRACTICE_TEMPLATE where CODE = 'warmup'",
                Integer.class)).isEqualTo(30);
    }

    @Test
    void usedTemplateStaysVisibleAfterUnshare() {
        UUID shared = template(alice, "shared", true);
        authenticator.withUser(bob, () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setKind(EntryKind.PRACTICE);
            e.setTemplate(dataManager.load(PracticeTemplate.class).id(shared).one());
            return dataManager.save(e);
        });
        jdbc.update("update PRACTICE_TEMPLATE set SHARED = false where ID = ?", shared);

        assertThat(visible(bob, shared)).isTrue();
        assertThat(authenticator.withUser(bob, () -> dataManager.load(PracticeColumn.class)
                .query("e.template.id = ?1", shared).list())).hasSize(1);
    }

    @Test
    void cannotAttachInvisibleTemplateToOwnEntry() {
        UUID priv = template(alice, "private", false);
        PracticeTemplate foreign = authenticator.withSystem(() -> unconstrained.load(PracticeTemplate.class)
                .id(priv).one());
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setKind(EntryKind.PRACTICE);
            e.setTemplate(foreign);
            return dataManager.save(e);
        }));
        assertThat(visible(bob, priv)).isFalse();
    }

    @Test
    void cannotUseColumnOfAnotherTemplate() {
        UUID priv = template(alice, "private", false);
        PracticeColumn foreignColumn = authenticator.withSystem(() -> unconstrained.load(PracticeColumn.class)
                .query("e.template.id = ?1", priv).one());
        PracticeTemplate warmup = authenticator.withSystem(() -> unconstrained.load(PracticeTemplate.class)
                .query("e.code = 'warmup'").one());
        assertThatThrownBy(() -> authenticator.withUser(bob, () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setKind(EntryKind.PRACTICE);
            e.setTemplate(warmup);
            com.company.diary.entity.Block b = dataManager.create(com.company.diary.entity.Block.class);
            b.setEntry(e);
            b.setPosition(0);
            b.setRowIndex(0);
            b.setColumn(foreignColumn);
            return dataManager.save(e, b);
        }));
    }
}
