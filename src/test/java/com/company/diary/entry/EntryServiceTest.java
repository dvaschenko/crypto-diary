package com.company.diary.entry;

import com.company.diary.doc.BlockDoc;
import com.company.diary.doc.ColumnDoc;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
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
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class EntryServiceTest {

    static final String USER = "entry-svc-u";

    @Autowired
    EntryService entryService;
    @Autowired
    DiaryCache cache;
    @Autowired
    VaultService vaultService;
    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(USER, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        as(() -> {
            vaultService.setup("pw".toCharArray());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(() -> {
            vaultService.lock();
            return null;
        });
        String owner = "(select ID from USER_ where USERNAME = ?)";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + owner, USER);
        jdbc.update("delete from USER_KEYS where USER_ID in " + owner, USER);
        users.removeAll(USER);
    }

    private <T> T as(Supplier<T> op) {
        return authenticator.withUser(USER, op::get);
    }

    private EntryDoc free(String title, LocalDate date, String text) {
        EntryDoc e = entryService.newEntry();
        e.setTitle(title);
        e.setDate(date);
        e.getBlocks().clear();
        e.getBlocks().add(BlockDoc.of(BlockType.PARAGRAPH, text));
        return cache.save(e);
    }

    private PracticeTemplate builtIn(String code) {
        return dataManager.load(PracticeTemplate.class).query("e.code = ?1", code)
                .fetchPlan(fp -> fp.addFetchPlan(io.jmix.core.FetchPlan.BASE).add("columns", io.jmix.core.FetchPlan.BASE))
                .one();
    }

    @Test
    void periodKindAndSearchFilters() {
        as(() -> {
            free("before", LocalDate.of(2026, 9, 30), "a");
            free("from", LocalDate.of(2026, 10, 1), "Видел ОРЛА");
            free("to", LocalDate.of(2026, 10, 3), "b");
            free("after", LocalDate.of(2026, 10, 4), "c");
            cache.save(entryService.newPractice(builtIn("gratitude")));
            assertThat(entryService.list(new EntryFilter(null, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3),
                    EntryKind.FREE, null, false))).extracting(EntryDoc::getTitle).containsExactly("to", "from");
            assertThat(entryService.list(new EntryFilter("орла", null, null, null, null, false)))
                    .extracting(EntryDoc::getTitle).containsExactly("from");
            assertThat(entryService.list(new EntryFilter(null, null, null, EntryKind.PRACTICE, null, false)))
                    .hasSize(1);
            return null;
        });
    }

    @Test
    void practiceCopiesColumnsAndRowsAndIsFilteredByTemplate() {
        as(() -> {
            EntryDoc warmup = cache.save(entryService.newPractice(builtIn("warmup")));
            assertThat(warmup.getKind()).isEqualTo(EntryKind.PRACTICE);
            assertThat(warmup.getColumns()).hasSize(3).allMatch(c -> c.getTitle() != null && !c.getTitle().isBlank());
            assertThat(warmup.getRows()).hasSize(30).allMatch(r -> r.size() == 3);
            EntryDoc pages = cache.save(entryService.newPractice(builtIn("morning-pages")));
            assertThat(pages.getRows()).hasSize(1);
            warmup.getRows().get(4).set(1, "смелее");
            cache.save(warmup);
            String key = entryService.templateKey(warmup);
            assertThat(entryService.usedTemplates()).hasSize(2);
            assertThat(entryService.list(new EntryFilter("смелее", null, null, null, key, false)))
                    .extracting(EntryDoc::getId).containsExactly(warmup.getId());
            assertThat(entryService.preview(warmup)).isEqualTo("смелее");
            return null;
        });
    }

    @Test
    void privateTemplateBecomesPractice() {
        as(() -> {
            TemplateDoc t = new TemplateDoc();
            t.setName("Мой шаблон");
            t.setRowCount(2);
            ColumnDoc c = new ColumnDoc();
            c.setId(java.util.UUID.randomUUID());
            c.setTitle("Что");
            c.setHint("подсказка");
            ColumnDoc archived = new ColumnDoc();
            archived.setId(java.util.UUID.randomUUID());
            archived.setTitle("Старая");
            archived.setArchived(true);
            t.getColumns().add(c);
            t.getColumns().add(archived);
            cache.save(t);
            EntryDoc e = entryService.newPractice(t);
            assertThat(e.getTemplate().getName()).isEqualTo("Мой шаблон");
            assertThat(e.getColumns()).singleElement().satisfies(col -> {
                assertThat(col.getTitle()).isEqualTo("Что");
                assertThat(col.getHint()).isEqualTo("подсказка");
            });
            assertThat(e.getRows()).hasSize(2);
            return null;
        });
    }

    @Test
    void trashRestoreAndPurge() {
        as(() -> {
            EntryDoc e = free("в корзину", LocalDate.now(), "x");
            entryService.trash(e.getId());
            assertThat(entryService.list(EntryFilter.all())).isEmpty();
            assertThat(entryService.list(EntryFilter.trashOnly())).extracting(EntryDoc::getId).containsExactly(e.getId());
            entryService.restore(e.getId());
            assertThat(entryService.list(EntryFilter.all())).hasSize(1);
            entryService.trash(e.getId());
            entryService.purgeTrash();
            assertThat(entryService.list(EntryFilter.trashOnly())).isEmpty();
            assertThat(jdbc.queryForObject("select count(*) from SEALED_DOCUMENT where ID = ?", Integer.class,
                    e.getId())).isZero();
            return null;
        });
    }
}
