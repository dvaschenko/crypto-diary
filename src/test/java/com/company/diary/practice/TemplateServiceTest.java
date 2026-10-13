package com.company.diary.practice;

import com.company.diary.doc.ColumnDoc;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class TemplateServiceTest {

    static final String PREFIX = "tpl-svc-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";

    @Autowired
    TemplateService templateService;
    @Autowired
    PracticeService practiceService;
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
        users.create(ALICE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOB, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        as(ALICE, () -> {
            vaultService.setup("pw".toCharArray());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(ALICE, () -> {
            vaultService.lock();
            return null;
        });
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from USER_KEYS where USER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(String user, Supplier<T> op) {
        return authenticator.withUser(user, op::get);
    }

    private static ColumnDoc column(String title) {
        ColumnDoc c = new ColumnDoc();
        c.setId(UUID.randomUUID());
        c.setTitle(title);
        return c;
    }

    @Test
    void copyOfBuiltInIsPrivateAndSealed() {
        as(ALICE, () -> {
            PracticeTemplate warmup = dataManager.load(PracticeTemplate.class).query("e.code = 'warmup'")
                    .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
            TemplateDoc copy = templateService.copyToMine(warmup);
            assertThat(copy.getName()).contains(practiceService.displayName(warmup));
            assertThat(copy.getColumns()).hasSize(3);
            assertThat(copy.getRowCount()).isEqualTo(30);
            assertThat(cache.templates()).extracting(TemplateDoc::getId).containsExactly(copy.getId());
            assertThat(jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where NAME = ?", Integer.class,
                    copy.getName())).isZero();
            return null;
        });
    }

    @Test
    void validationRejectsBadTemplates() {
        as(ALICE, () -> {
            TemplateDoc t = new TemplateDoc();
            t.setName(" ");
            t.getColumns().add(column("c"));
            assertThatThrownBy(() -> templateService.save(t)).isInstanceOf(PracticeTemplateInvalidException.class);
            t.setName("ok");
            t.getColumns().get(0).setArchived(true);
            assertThatThrownBy(() -> templateService.save(t)).isInstanceOf(PracticeTemplateInvalidException.class);
            t.getColumns().get(0).setArchived(false);
            t.setRowCount(0);
            assertThatThrownBy(() -> templateService.save(t)).isInstanceOf(PracticeTemplateInvalidException.class);
            t.setRowCount(null);
            templateService.save(t);
            assertThat(cache.templates()).hasSize(1);
            return null;
        });
    }

    @Test
    void shareCreatesOpenCopyVisibleToOthersUnshareRemovesIt() {
        TemplateDoc t = as(ALICE, () -> {
            TemplateDoc doc = new TemplateDoc();
            doc.setName("Алисин шаблон");
            doc.getColumns().add(column("Мысль"));
            templateService.save(doc);
            templateService.share(doc);
            assertThat(doc.getSharedCopyId()).isNotNull();
            return doc;
        });
        as(BOB, () -> {
            assertThat(practiceService.library(PracticeTab.SHARED)).extracting(PracticeTemplate::getName)
                    .containsExactly("Алисин шаблон");
            return null;
        });
        as(ALICE, () -> {
            t.setName("Переименован");
            templateService.save(t);
            return null;
        });
        as(BOB, () -> {
            assertThat(practiceService.library(PracticeTab.SHARED)).extracting(PracticeTemplate::getName)
                    .containsExactly("Переименован");
            return null;
        });
        as(ALICE, () -> {
            templateService.unshare(t);
            assertThat(t.getSharedCopyId()).isNull();
            return null;
        });
        as(BOB, () -> {
            assertThat(practiceService.library(PracticeTab.SHARED)).isEmpty();
            return null;
        });
    }

    @Test
    void deleteSharedTemplateRemovesBoth() {
        as(ALICE, () -> {
            TemplateDoc doc = new TemplateDoc();
            doc.setName("Удаляемый");
            doc.getColumns().add(column("x"));
            templateService.save(doc);
            templateService.share(doc);
            templateService.delete(doc);
            assertThat(cache.templates()).isEmpty();
            assertThat(jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where NAME = 'Удаляемый'",
                    Integer.class)).isZero();
            return null;
        });
    }
}
