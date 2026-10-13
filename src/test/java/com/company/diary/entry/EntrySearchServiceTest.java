package com.company.diary.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class EntrySearchServiceTest {

    static final String PREFIX = "search-test-";

    @Autowired
    EntrySearchService searchService;
    @Autowired
    DataManager dataManager;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String username = PREFIX + "u";

    @BeforeEach
    void setUp() {
        users.create(username, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(PREFIX + "other", DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        authenticator.withUser(PREFIX + "other", () -> {
            entry("Чужие горы", "чужой текст", false);
            return null;
        });
        authenticator.withUser(username, () -> {
            vaultService.setup("pw".toCharArray());
            entry("Поход в горы", "Видел орла", false);
            entry("Работа", "Секретный план Орлан", true);
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        authenticator.withUser(username, () -> {
            vaultService.lock();
            return null;
        });
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private void entry(String title, String text, boolean locked) {
        Entry e = dataManager.create(Entry.class);
        e.setEntryDate(LocalDate.now());
        e.setTitle(title);
        Block b = dataManager.create(Block.class);
        b.setEntry(e);
        b.setPosition(0);
        b.getContent().setPlain(text);
        b.getContent().setLocked(locked);
        dataManager.save(e, b);
    }

    @Test
    void findsByTitleAndOpenBlocksIgnoringCase() {
        authenticator.withUser(username, () -> {
            assertThat(searchService.search("ГОРЫ", 0, 50)).extracting(Entry::getTitle).containsExactly("Поход в горы");
            assertThat(searchService.search("орла", 0, 50)).extracting(Entry::getTitle).containsExactly("Поход в горы");
            return null;
        });
    }

    @Test
    void lockedBlocksAreNotSearchable() {
        authenticator.withUser(username, () -> {
            assertThat(searchService.search("Орлан", 0, 50)).isEmpty();
            return null;
        });
    }

    @Test
    void emptyQueryReturnsOnlyOwnEntries() {
        authenticator.withUser(username, () -> {
            assertThat(searchService.search(" ", 0, 50)).extracting(Entry::getTitle)
                    .containsExactlyInAnyOrder("Поход в горы", "Работа");
            return null;
        });
    }

    private Entry entryOn(String title, LocalDate date) {
        Entry e = dataManager.create(Entry.class);
        e.setTitle(title);
        e.setEntryDate(date);
        return dataManager.save(e);
    }

    private PracticeTemplate builtInTemplate(String code) {
        return dataManager.load(PracticeTemplate.class).query("e.code = ?1", code).one();
    }

    private Entry practiceOn(PracticeTemplate template, LocalDate date) {
        Entry e = dataManager.create(Entry.class);
        e.setEntryDate(date);
        e.setKind(EntryKind.PRACTICE);
        e.setTemplate(template);
        return dataManager.save(e);
    }

    @Test
    void periodBoundsInclusive() {
        authenticator.withUser(username, () -> {
            entryOn("f-before", LocalDate.of(2026, 9, 30));
            entryOn("f-from", LocalDate.of(2026, 10, 1));
            entryOn("f-to", LocalDate.of(2026, 10, 3));
            entryOn("f-after", LocalDate.of(2026, 10, 4));
            List<Entry> found = searchService.search(new EntryFilter("f-", LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 3), null, null), 0, 50);
            assertThat(found).extracting(Entry::getTitle).containsExactly("f-to", "f-from");
            assertThat(searchService.search(new EntryFilter("f-", null, LocalDate.of(2026, 9, 30), null, null), 0, 50))
                    .extracting(Entry::getTitle).containsExactly("f-before");
            return null;
        });
    }

    @Test
    void kindFilter() {
        authenticator.withUser(username, () -> {
            practiceOn(builtInTemplate("gratitude"), LocalDate.now());
            assertThat(searchService.search(new EntryFilter(null, null, null, EntryKind.PRACTICE, null), 0, 50))
                    .hasSize(1).allMatch(e -> e.getKind() == EntryKind.PRACTICE);
            assertThat(searchService.search(new EntryFilter(null, null, null, EntryKind.FREE, null), 0, 50))
                    .extracting(Entry::getTitle).containsExactlyInAnyOrder("Поход в горы", "Работа");
            return null;
        });
    }

    @Test
    void templateFilterOnlyOwnEntries() {
        PracticeTemplate gratitude = authenticator.withUser(username, () -> builtInTemplate("gratitude"));
        authenticator.withUser(PREFIX + "other", () -> {
            practiceOn(gratitude, LocalDate.now());
            return practiceOn(builtInTemplate("warmup"), LocalDate.now());
        });
        authenticator.withUser(username, () -> {
            Entry mine = practiceOn(gratitude, LocalDate.now());
            practiceOn(builtInTemplate("morning-pages"), LocalDate.now());
            assertThat(searchService.search(new EntryFilter(null, null, null, null, gratitude), 0, 50))
                    .extracting(Entry::getId).containsExactly(mine.getId());
            assertThat(searchService.usedTemplates()).extracting(PracticeTemplate::getCode)
                    .containsExactlyInAnyOrder("gratitude", "morning-pages");
            return null;
        });
    }

    @Test
    void filtersCombineWithSearch() {
        authenticator.withUser(username, () -> {
            entryOn("Поход в лес", LocalDate.of(2026, 1, 5));
            assertThat(searchService.search(new EntryFilter("поход", LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 1, 31), EntryKind.FREE, null), 0, 50))
                    .extracting(Entry::getTitle).containsExactly("Поход в лес");
            return null;
        });
    }
}
