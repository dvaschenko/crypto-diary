package com.company.diary.practice;

import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class PracticeServiceTest {

    static final String PREFIX = "practice-svc-";

    @Autowired
    PracticeService practiceService;
    @Autowired
    DataManager dataManager;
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

    private PracticeTemplate template(String user, String name, boolean shared) {
        return authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName(name);
            t.setShared(shared);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("Колонка");
            c.setHint("подсказка");
            dataManager.save(t, c);
            return t;
        });
    }

    @Test
    void tabsSplitLibrary() {
        template(alice, "alice-shared", true);
        template(alice, "alice-private", false);
        template(bob, "bob-own", false);
        authenticator.withUser(bob, () -> {
            assertThat(practiceService.library(PracticeTab.BUILT_IN)).hasSize(4);
            assertThat(practiceService.library(PracticeTab.SHARED)).extracting(PracticeTemplate::getName)
                    .containsExactly("alice-shared");
            assertThat(practiceService.library(PracticeTab.SHARED).get(0).getOwner().getUsername())
                    .isEqualTo(alice);
            assertThat(practiceService.library(PracticeTab.MINE)).extracting(PracticeTemplate::getName)
                    .containsExactly("bob-own");
            return null;
        });
    }

    @Test
    void builtInNamesAreTranslated() {
        authenticator.withUser(alice, () -> {
            PracticeTemplate warmup = practiceService.library(PracticeTab.BUILT_IN).stream()
                    .filter(t -> "warmup".equals(t.getCode())).findFirst().orElseThrow();
            assertThat(practiceService.displayName(warmup)).isNotBlank().isNotEqualTo("warmup");
            assertThat(practiceService.activeColumns(warmup)).extracting(practiceService::columnTitle)
                    .doesNotContainNull().doesNotHaveDuplicates().hasSize(3);
            return null;
        });
    }

    @Test
    void copyToMineCreatesPrivateCopyWithColumns() {
        authenticator.withUser(bob, () -> {
            PracticeTemplate warmup = practiceService.library(PracticeTab.BUILT_IN).stream()
                    .filter(t -> "warmup".equals(t.getCode())).findFirst().orElseThrow();
            PracticeTemplate copy = practiceService.copyToMine(warmup);
            assertThat(copy.getBuiltIn()).isFalse();
            assertThat(copy.getShared()).isFalse();
            assertThat(copy.getRowCount()).isEqualTo(30);
            assertThat(practiceService.library(PracticeTab.MINE)).singleElement().satisfies(t -> {
                assertThat(t.getName()).endsWith(")");
                assertThat(practiceService.activeColumns(t)).extracting(PracticeColumn::getTitle)
                        .doesNotContainNull().hasSize(3);
            });
            return null;
        });
    }

    @Test
    void unusedTemplateIsDeletedUsedOneArchived() {
        PracticeTemplate unused = template(alice, "unused", true);
        PracticeTemplate used = template(alice, "used", true);
        authenticator.withUser(bob, () -> {
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.now());
            e.setKind(EntryKind.PRACTICE);
            e.setTemplate(dataManager.load(PracticeTemplate.class).id(used.getId()).one());
            return dataManager.save(e);
        });
        authenticator.withUser(alice, () -> {
            assertThat(practiceService.deleteOrArchive(unused)).isTrue();
            assertThat(practiceService.deleteOrArchive(
                    dataManager.load(PracticeTemplate.class).id(used.getId()).one())).isFalse();
            assertThat(practiceService.library(PracticeTab.MINE)).isEmpty();
            return null;
        });
        assertThat(jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where ID = ?", Integer.class,
                unused.getId())).isZero();
        assertThat(authenticator.withUser(bob, () ->
                dataManager.load(PracticeTemplate.class).id(used.getId()).optional())).isPresent();
    }
}
