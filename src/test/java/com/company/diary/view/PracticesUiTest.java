package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.EntryKind;
import com.company.diary.practice.PracticeTab;
import com.company.diary.vault.VaultService;
import com.company.diary.view.entry.EntryEditorView;
import com.company.diary.view.practice.PracticesView;
import com.company.diary.view.practice.TemplateEditorView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextField;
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

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class PracticesUiTest {

    static final String PW = "Kx7#vQ2!mZp9@Lw4&rT";

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    DiaryCache cache;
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
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in " + admin + " and BUILT_IN = false");
        jdbc.update("delete from USER_KEYS where USER_ID in " + admin);
    }

    private PracticesView library(PracticeTab tab) throws Exception {
        viewNavigators.view(UiTestUtils.getCurrentView(), PracticesView.class).navigate();
        PracticesView view = UiTestUtils.getCurrentView();
        Method m = PracticesView.class.getDeclaredMethod("showTab", PracticeTab.class);
        m.setAccessible(true);
        m.invoke(view, tab);
        return view;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Component> T c(View<?> view, String id) {
        return (T) UiComponentUtils.findComponent(view, id).orElseThrow(() -> new AssertionError("no " + id));
    }

    private static boolean has(View<?> view, String id) {
        return UiComponentUtils.findComponent(view, id).isPresent();
    }

    private static Object call(Object target, String method) throws Exception {
        Method m = target.getClass().getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(target);
    }

    @Test
    void builtInPracticeCanBeFilledBlind() throws Exception {
        vaultService.lock();
        PracticesView view = library(PracticeTab.BUILT_IN);
        this.<Button>c(view, "fill-gratitude").click();
        View<?> current = UiTestUtils.getCurrentView();
        assertThat((Object) current).isInstanceOf(EntryEditorView.class);
        assertThat(has(current, "blindNote")).isTrue();
        EntryDoc doc = (EntryDoc) call(current, "document");
        assertThat(doc.getKind()).isEqualTo(EntryKind.PRACTICE);
        assertThat(doc.getRows()).hasSize(3);
    }

    @Test
    void ownTemplatesNeedTheDiaryOpen() throws Exception {
        vaultService.lock();
        PracticesView view = library(PracticeTab.MINE);
        assertThat(has(view, "mine-open")).isTrue();
        assertThat(has(view, "createTemplateButton")).isFalse();
    }

    @Test
    void copyEditAndFillOwnTemplate() throws Exception {
        vaultService.unlock(PW.toCharArray());
        PracticesView view = library(PracticeTab.BUILT_IN);
        this.<Button>c(view, "copy-warmup").click();
        View<?> editor = UiTestUtils.getCurrentView();
        assertThat((Object) editor).isInstanceOf(TemplateEditorView.class);
        TextField name = c(editor, "nameField");
        name.setValue("Моя разминка");
        this.<TextField>c(editor, "column-0-title").setValue("Хочу");
        this.<Button>c(editor, "column-2-remove").click();
        this.<Button>c(editor, "saveTemplateButton").click();
        TemplateDoc saved = cache.templates().get(0);
        assertThat(saved.getName()).isEqualTo("Моя разминка");
        assertThat(saved.getColumns()).filteredOn(col -> !col.isArchived()).hasSize(2);

        PracticesView mine = library(PracticeTab.MINE);
        this.<Button>c(mine, "fill-" + saved.getId()).click();
        EntryDoc doc = (EntryDoc) call(UiTestUtils.getCurrentView(), "document");
        assertThat(doc.getColumns().get(0).getTitle()).isEqualTo("Хочу");
        assertThat(doc.getColumns()).hasSize(2);
    }

    @Test
    void templateWithoutNameIsNotSaved() throws Exception {
        vaultService.unlock(PW.toCharArray());
        PracticesView view = library(PracticeTab.MINE);
        this.<Button>c(view, "createTemplateButton").click();
        View<?> editor = UiTestUtils.getCurrentView();
        this.<TextField>c(editor, "column-0-title").setValue("Колонка");
        this.<Button>c(editor, "saveTemplateButton").click();
        assertThat(cache.templates()).isEmpty();
        assertThat((Object) UiTestUtils.getCurrentView()).isInstanceOf(TemplateEditorView.class);
    }
}
