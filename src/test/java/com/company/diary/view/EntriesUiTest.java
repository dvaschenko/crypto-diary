package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.entry.EntriesView;
import com.company.diary.view.entry.EntryEditorView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteParameters;
import io.jmix.core.DataManager;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.UiComponentUtils;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import io.jmix.flowui.view.View;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class EntriesUiTest {

    static final String PW = "Kx7#vQ2!mZp9@Lw4&rT";

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    DiaryCache cache;
    @Autowired
    DataManager dataManager;
    @Autowired
    CurrentAuthentication currentAuthentication;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        cleanUp();
        vaultService.setup(PW.toCharArray());
    }

    @AfterEach
    void tearDown() {
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        vaultService.lock();
        String admin = "(select ID from USER_ where USERNAME = 'admin')";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + admin);
        jdbc.update("delete from USER_KEYS where USER_ID in " + admin);
    }

    private EntriesView list() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntriesView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    private EntryEditorView editor(String id, String template) {
        var nav = viewNavigators.view(UiTestUtils.getCurrentView(), EntryEditorView.class)
                .withRouteParameters(new RouteParameters("id", id));
        if (template != null) {
            nav = nav.withQueryParameters(QueryParameters.of("template", template));
        }
        nav.navigate();
        return UiTestUtils.getCurrentView();
    }

    private static boolean has(View<?> view, String id) {
        return UiComponentUtils.findComponent(view, id).isPresent();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Component> T c(View<?> view, String id) {
        return (T) UiComponentUtils.findComponent(view, id).orElseThrow(() -> new AssertionError("no " + id));
    }

    @SuppressWarnings("unchecked")
    private <T> T call(Object target, String method) throws Exception {
        Method m = target.getClass().getDeclaredMethod(method);
        m.setAccessible(true);
        return (T) m.invoke(target);
    }

    private VaultUiEvent event(boolean locked) {
        return new VaultUiEvent(this, ((User) currentAuthentication.getUser()).getId(), locked);
    }

    @Test
    void hiddenDiaryShowsNothingButBlindWriting() {
        vaultService.lock();
        EntriesView view = list();
        assertThat(has(view, "hidden-panel")).isTrue();
        assertThat(has(view, "entriesGrid")).isFalse();
        assertThat(has(view, "hidden-new-entry")).isTrue();
    }

    @Test
    void blindEntryAppearsAfterOpening() throws Exception {
        vaultService.lock();
        EntryEditorView editor = editor("new", null);
        assertThat(has(editor, "blindNote")).isTrue();
        this.<TextField>c(editor, "titleField").setValue("вслепую");
        this.<TextArea>c(editor, "block-0-text").setValue("написано при закрытом дневнике");
        assertThat(jdbc.queryForObject("select count(*) from SEALED_DOCUMENT", Integer.class)).isEqualTo(1);

        vaultService.unlock(PW.toCharArray());
        EntriesView view = list();
        List<EntryDoc> shown = call(view, "shownEntries");
        assertThat(shown).singleElement().satisfies(e -> {
            assertThat(e.getTitle()).isEqualTo("вслепую");
            assertThat(e.getBlocks().get(0).getText()).isEqualTo("написано при закрытом дневнике");
        });
    }

    @Test
    void editorSavesBlocksAndListSearches() throws Exception {
        vaultService.unlock(PW.toCharArray());
        EntryEditorView editor = editor("new", null);
        assertThat(has(editor, "blindNote")).isFalse();
        TextArea first = c(editor, "block-0-text");
        assertThat(first.getElement().getAttribute("spellcheck")).isEqualTo("false");
        first.setValue("первый абзац про горы");
        this.<Button>c(editor, "addBlockButton").click();
        this.<TextArea>c(editor, "block-1-text").setValue("второй");
        this.<Button>c(editor, "block-1-up").click();
        EntryDoc doc = call(editor, "document");
        assertThat(doc.getBlocks()).extracting(b -> b.getText()).containsExactly("второй", "первый абзац про горы");

        EntriesView view = list();
        this.<TextField>c(view, "searchField").setValue("ГОРЫ");
        List<EntryDoc> shown = call(view, "shownEntries");
        assertThat(shown).extracting(EntryDoc::getId).containsExactly(doc.getId());
        this.<TextField>c(view, "searchField").setValue("нет такого");
        assertThat(this.<List<EntryDoc>>call(view, "shownEntries")).isEmpty();
    }

    @Test
    void hideAllWhileEditingDropsTheText() throws Exception {
        vaultService.unlock(PW.toCharArray());
        EntryEditorView editor = editor("new", null);
        this.<TextArea>c(editor, "block-0-text").setValue("сокровенное");
        EntryDoc doc = call(editor, "document");
        EntryEditorView opened = editor(doc.getId().toString(), null);
        assertThat(this.<TextArea>c(opened, "block-0-text").getValue()).isEqualTo("сокровенное");

        vaultService.lock();
        opened.onVaultUiEvent(event(true));
        assertThat(has(opened, "block-0-text")).isFalse();
        assertThat(has(opened, "hidden-panel")).isTrue();
        assertThat((Object) call(opened, "document")).isNull();

        vaultService.unlock(PW.toCharArray());
        opened.onVaultUiEvent(event(false));
        assertThat(this.<TextArea>c(opened, "block-0-text").getValue()).isEqualTo("сокровенное");
    }

    @Test
    void practiceFromBuiltInTemplateIsATable() throws Exception {
        vaultService.unlock(PW.toCharArray());
        PracticeTemplate warmup = dataManager.load(PracticeTemplate.class).query("e.code = 'warmup'").one();
        EntryEditorView editor = editor("new", warmup.getId().toString());
        assertThat(has(editor, "cell-29-2")).isTrue();
        assertThat(has(editor, "cell-30-0")).isFalse();
        assertThat(has(editor, "addRowButton")).isFalse();
        this.<TextArea>c(editor, "cell-3-1").setValue("смелее");
        EntryDoc doc = call(editor, "document");
        assertThat(doc.getRows().get(3).get(1)).isEqualTo("смелее");
        assertThat(cache.find(doc.getId(), EntryDoc.class)).isPresent();

        PracticeTemplate pages = dataManager.load(PracticeTemplate.class).query("e.code = 'morning-pages'").one();
        EntryEditorView free = editor("new", pages.getId().toString());
        this.<Button>c(free, "addRowButton").click();
        assertThat(has(free, "cell-1-0")).isTrue();
    }

    @Test
    void trashFromEditorAndRestoreFromList() throws Exception {
        vaultService.unlock(PW.toCharArray());
        EntryEditorView editor = editor("new", null);
        this.<TextArea>c(editor, "block-0-text").setValue("удалю");
        this.<Button>c(editor, "trashButton").click();
        EntriesView view = list();
        assertThat(this.<List<EntryDoc>>call(view, "shownEntries")).isEmpty();
        this.<com.vaadin.flow.component.checkbox.Checkbox>c(view, "trashField").setValue(true);
        assertThat(this.<List<EntryDoc>>call(view, "shownEntries")).hasSize(1);
    }

    @Test
    void hideAllHidesBlindTextToo() throws Exception {
        vaultService.lock();
        EntryEditorView editor = editor("new", null);
        this.<TextArea>c(editor, "block-0-text").setValue("вслепую при ком-то");
        vaultService.lock(); // Hide all while writing blind
        editor.onVaultUiEvent(event(true));
        assertThat(has(editor, "block-0-text")).isFalse();
        assertThat(has(editor, "hidden-panel")).isTrue();
        assertThat((Object) call(editor, "document")).isNull();
        assertThat(jdbc.queryForObject("select count(*) from SEALED_DOCUMENT", Integer.class)).isEqualTo(1);
        vaultService.unlock(PW.toCharArray());
        editor.onVaultUiEvent(event(false));
        assertThat(this.<TextArea>c(editor, "block-0-text").getValue()).isEqualTo("вслепую при ком-то");
    }

    @Test
    void erasedDiaryDropsTheBlindEditorAndItsText() throws Exception {
        vaultService.lock();
        EntryEditorView editor = editor("new", null);
        this.<TextArea>c(editor, "block-0-text").setValue("до паники");
        EntryDoc doc = call(editor, "document");
        vaultService.erase();
        editor.onVaultUiEvent(new VaultUiEvent(this, ((User) currentAuthentication.getUser()).getId(), true, true));
        assertThat((Object) call(editor, "document")).isNull();
        vaultService.setup(PW.toCharArray());
        // an old copy of the document cannot come back into the new diary
        doc.setTitle("воскрешение");
        assertThat(jdbc.queryForObject("select count(*) from SEALED_DOCUMENT", Integer.class)).isZero();
    }
}
