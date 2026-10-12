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

import java.time.LocalDate;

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
}
