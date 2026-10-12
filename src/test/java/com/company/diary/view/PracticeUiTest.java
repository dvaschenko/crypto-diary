package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.vault.VaultService;
import com.company.diary.view.entry.EntryDetailView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.QueryParameters;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.UiComponentUtils;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class PracticeUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        // UiTest's default user is not persisted; act as the real admin from the database
        authenticator.begin("admin");
        if (!vaultService.hasVault()) {
            vaultService.setup("pw".toCharArray());
        }
        vaultService.lock();
    }

    @AfterEach
    void tearDown() {
        vaultService.lock();
        jdbc.update("delete from ENTRY where TITLE like 'practice-ui-%'");
        jdbc.update("delete from PRACTICE_TEMPLATE where NAME like 'practice-ui-%'");
        authenticator.end();
    }

    private PracticeTemplate builtIn(String code) {
        return dataManager.load(PracticeTemplate.class).query("e.code = ?1", code)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
    }

    private EntryDetailView startPractice(PracticeTemplate template, String title) {
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class)
                .newEntity()
                .withQueryParameters(QueryParameters.of(EntryDetailView.TEMPLATE_PARAM, template.getId().toString()))
                .navigate();
        EntryDetailView view = UiTestUtils.getCurrentView();
        assertThat(view.getEditedEntity().getKind()).isEqualTo(EntryKind.PRACTICE);
        view.getEditedEntity().setTitle(title);
        return view;
    }

    private EntryDetailView reopen(EntryDetailView view) {
        Entry saved = dataManager.load(Entry.class).id(view.getEditedEntity().getId()).one();
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class).editEntity(saved).navigate();
        return UiTestUtils.getCurrentView();
    }

    private boolean has(Component view, String id) {
        return UiComponentUtils.findComponent(view, id).isPresent();
    }

    @Test
    void warmupOpensAs30By3() {
        EntryDetailView view = startPractice(builtIn("warmup"), "practice-ui-warmup");
        assertThat(has(view, "cell-29-2-text")).isTrue();
        assertThat(has(view, "cell-30-0-text")).isFalse();
        assertThat(has(view, "cell-0-3-text")).isFalse();
        assertThat(UiTestUtils.<Button>getComponent(view, "addRowButton").isVisible()).isFalse();
        assertThat(((TextArea) UiTestUtils.getComponent(view, "cell-0-0-text")).getPlaceholder()).isNotBlank();
    }

    @Test
    void rowLockSealsAllCellsOfRow() {
        EntryDetailView view = startPractice(builtIn("warmup"), "practice-ui-lock");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-0-text")).setValue("хочу море");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-1-text")).setValue("стать спокойнее");

        view.lockRow(0); // vault closed → dialog, nothing locked yet
        assertThat(jdbc.queryForObject("""
                select count(*) from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID
                where e.TITLE = 'practice-ui-lock' and b.CONTENT_LOCKED = true""", Integer.class)).isZero();

        vaultService.unlock("pw".toCharArray());
        view.lockRow(0);

        assertThat(jdbc.queryForObject("""
                select count(*) from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID
                where e.TITLE = 'practice-ui-lock' and b.ROW_INDEX = 0
                  and (b.CONTENT_LOCKED = false or b.CONTENT_PLAIN is not null)""", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID
                where e.TITLE = 'practice-ui-lock' and b.ROW_INDEX = 0""", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("""
                select count(*) from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID
                where e.TITLE = 'practice-ui-lock' and b.ROW_INDEX = 1 and b.CONTENT_LOCKED = true""",
                Integer.class)).isZero();
    }

    @Test
    void freeRowsGrowAndPersist() {
        EntryDetailView view = startPractice(builtIn("morning-pages"), "practice-ui-free");
        assertThat(has(view, "cell-0-0-text")).isTrue();
        assertThat(has(view, "cell-1-0-text")).isFalse();
        Button addRow = UiTestUtils.getComponent(view, "addRowButton");
        assertThat(addRow.isVisible()).isTrue();
        addRow.click();
        ((TextArea) UiTestUtils.getComponent(view, "cell-1-0-text")).setValue("вторая мысль");

        EntryDetailView reopened = reopen(view);
        assertThat(((TextArea) UiTestUtils.getComponent(reopened, "cell-1-0-text")).getValue())
                .isEqualTo("вторая мысль");
        assertThat(has(reopened, "cell-2-0-text")).isFalse();
    }

    @Test
    void practiceAfterTemplateEditShowsOldAndNewColumns() {
        PracticeTemplate t = dataManager.create(PracticeTemplate.class);
        t.setName("practice-ui-tpl");
        t.setRowCount(1);
        PracticeColumn first = dataManager.create(PracticeColumn.class);
        first.setTemplate(t);
        first.setPosition(0);
        first.setTitle("first");
        PracticeColumn keep = dataManager.create(PracticeColumn.class);
        keep.setTemplate(t);
        keep.setPosition(1);
        keep.setTitle("keep");
        dataManager.save(t, first, keep);
        EntryDetailView view = startPractice(builtIn0(t), "practice-ui-edit");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-0-text")).setValue("старый ответ");

        // the author archives the first column and adds a third one
        jdbc.update("update PRACTICE_COLUMN set ARCHIVED = true where ID = ?", first.getId());
        PracticeColumn third = dataManager.create(PracticeColumn.class);
        third.setTemplate(dataManager.load(PracticeTemplate.class).id(t.getId()).one());
        third.setPosition(2);
        third.setTitle("third");
        dataManager.save(third);

        EntryDetailView reopened = reopen(view);
        assertThat(((TextArea) UiTestUtils.getComponent(reopened, "cell-0-0-text")).getValue())
                .isEqualTo("старый ответ");
        assertThat(has(reopened, "cell-0-2-text")).isTrue();
    }

    private PracticeTemplate builtIn0(PracticeTemplate t) {
        return dataManager.load(PracticeTemplate.class).id(t.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
    }

    private PracticeTemplate userTemplate(String name, Integer rows, String... columns) {
        PracticeTemplate t = dataManager.create(PracticeTemplate.class);
        t.setName(name);
        t.setRowCount(rows);
        io.jmix.core.SaveContext ctx = new io.jmix.core.SaveContext().saving(t);
        for (int i = 0; i < columns.length; i++) {
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(i);
            c.setTitle(columns[i]);
            ctx.saving(c);
        }
        dataManager.save(ctx);
        return builtIn0(t);
    }

    @Test
    void reducingRowCountKeepsFilledRowsVisible() {
        PracticeTemplate t = userTemplate("practice-ui-rows", 5, "a");
        EntryDetailView view = startPractice(t, "practice-ui-rows");
        ((TextArea) UiTestUtils.getComponent(view, "cell-4-0-text")).setValue("пятая строка");

        jdbc.update("update PRACTICE_TEMPLATE set ROW_COUNT = 2 where ID = ?", t.getId());

        EntryDetailView reopened = reopen(view);
        assertThat(((TextArea) UiTestUtils.getComponent(reopened, "cell-4-0-text")).getValue())
                .isEqualTo("пятая строка");
    }

    @Test
    void rowLockIgnoresHiddenArchivedColumn() {
        PracticeTemplate t = userTemplate("practice-ui-arch", null, "a", "b");
        EntryDetailView view = startPractice(t, "practice-ui-arch");
        ((TextArea) UiTestUtils.getComponent(view, "cell-0-0-text")).setValue("ответ");
        PracticeColumn b = t.getColumns().stream().filter(c -> c.getPosition() == 1).findFirst().orElseThrow();
        jdbc.update("update PRACTICE_COLUMN set ARCHIVED = true where ID = ?", b.getId());

        EntryDetailView reopened = reopen(view);
        assertThat(has(reopened, "cell-0-1-text")).isFalse();
        UiTestUtils.<Button>getComponent(reopened, "addRowButton").click();
        vaultService.unlock("pw".toCharArray());
        reopened.lockRow(0);

        assertThat(has(reopened, "cell-0-1-text")).isFalse();
        assertThat(has(reopened, "cell-0-1-hidden")).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from BLOCK where COLUMN_ID = ? and CONTENT_LOCKED = true",
                Integer.class, b.getId())).isZero();
    }
}
