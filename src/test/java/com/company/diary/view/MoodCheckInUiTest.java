package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.Entry;
import com.company.diary.vault.VaultService;
import com.company.diary.view.entry.EntryDetailView;
import com.company.diary.view.entry.EntryListView;
import com.company.diary.view.mood.MoodCheckInForm;
import com.company.diary.view.mood.MoodDialogs;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import io.jmix.core.DataManager;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class MoodCheckInUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    MoodDialogs moodDialogs;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        if (!vaultService.hasVault()) {
            vaultService.setup("pw".toCharArray());
        }
        vaultService.lock();
        cleanUp();
    }

    @AfterEach
    void tearDown() {
        vaultService.lock();
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        String admin = "(select ID from USER_ where USERNAME = 'admin')";
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in " + admin);
        jdbc.update("delete from EMOTION_TAG where NAME like 'ui-%' and OWNER_ID in " + admin);
        jdbc.update("delete from ENTRY where TITLE like 'mood-ui-%'");
    }

    private EmotionTag tag(String code) {
        return dataManager.load(EmotionTag.class).query("e.code = ?1", code).one();
    }

    @SuppressWarnings("unchecked")
    private <T extends Component> T find(Component root, String id) {
        return (T) UiComponentUtils.findComponent(root, id).orElseThrow(() -> new AssertionError("no " + id));
    }

    private int count() {
        return jdbc.queryForObject("select count(*) from MOOD_CHECK_IN", Integer.class);
    }

    private boolean dialogOpen(MoodCheckInForm form) {
        return form.getParent().map(p -> p instanceof Dialog d && d.isOpened()).orElse(false);
    }

    @Test
    void quickCheckInCreatesMoodCheckInWithTags() {
        MoodCheckInForm form = moodDialogs.open(null, () -> {});
        form.selectScore(4);
        form.toggleTag(tag("joy"));
        form.toggleTag(tag("calm"));
        form.toggleTag(tag("calm"));
        ((TextField) find(form, "mood-new-tag")).setValue("ui-скука");
        ((Button) find(form, "mood-add-tag")).click();
        ((Button) find(form, "mood-save")).click();

        assertThat(jdbc.queryForObject("select SCORE from MOOD_CHECK_IN", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForList("""
                select coalesce(t.CODE, t.NAME) from MOOD_CHECK_IN_TAG x join EMOTION_TAG t on t.ID = x.TAG_ID""",
                String.class)).containsExactlyInAnyOrder("joy", "ui-скука");
        assertThat(dialogOpen(form)).isFalse();
    }

    @Test
    void scoreButtonsAndTagChipsExist() {
        MoodCheckInForm form = moodDialogs.open(null, () -> {});
        for (int i = 1; i <= 5; i++) {
            assertThat(UiComponentUtils.findComponent(form, "mood-score-" + i)).isPresent();
        }
        assertThat(UiComponentUtils.findComponent(form, "mood-tag-loneliness")).isPresent();
        ((Button) find(form, "mood-score-3")).click();
        assertThat(((Button) find(form, "mood-score-3")).getThemeNames()).contains("primary");
        assertThat(((Button) find(form, "mood-score-4")).getThemeNames()).doesNotContain("primary");
    }

    @Test
    void saveWithoutScoreKeepsDialogOpen() {
        MoodCheckInForm form = moodDialogs.open(null, () -> {});
        form.toggleTag(tag("joy"));
        form.save();
        assertThat(count()).isZero();
        assertThat(dialogOpen(form)).isTrue();
    }

    @Test
    void lockedNoteWaitsForUnlock() {
        MoodCheckInForm form = moodDialogs.open(null, () -> {});
        form.selectScore(2);
        ((TextArea) find(form, "mood-note")).setValue("тяжёлый день");
        ((Checkbox) find(form, "mood-note-lock")).setValue(true);
        form.save(); // vault closed → password dialog, nothing saved
        assertThat(count()).isZero();
        assertThat(dialogOpen(form)).isTrue();
        assertThat(((TextArea) find(form, "mood-note")).getValue()).isEqualTo("тяжёлый день");

        vaultService.unlock("pw".toCharArray());
        form.save();
        assertThat(jdbc.queryForObject(
                "select NOTE_PLAIN is null and NOTE_CIPHER is not null and NOTE_LOCKED from MOOD_CHECK_IN",
                Boolean.class)).isTrue();
    }

    @Test
    void entryButtonLinksCheckInToEntry() {
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class).newEntity().navigate();
        EntryDetailView view = UiTestUtils.getCurrentView();
        view.getEditedEntity().setTitle("mood-ui-entry");
        ((Button) UiTestUtils.getComponent(view, "moodButton")).click();

        UUID entryId = jdbc.queryForObject("select ID from ENTRY where TITLE = 'mood-ui-entry'", UUID.class);
        MoodCheckInForm form = moodDialogs.lastForm();
        form.selectScore(5);
        form.save();
        assertThat(jdbc.queryForObject("select ENTRY_ID from MOOD_CHECK_IN", UUID.class)).isEqualTo(entryId);
    }

    @Test
    void headerButtonOpensDialog() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntryListView.class).navigate();
        Button button = com.vaadin.flow.component.UI.getCurrent().getChildren()
                .map(root -> UiComponentUtils.findComponent(root, "moodButton"))
                .flatMap(java.util.Optional::stream)
                .map(Button.class::cast).findFirst().orElseThrow();
        MoodCheckInForm before = moodDialogs.lastForm();
        button.click();
        assertThat(moodDialogs.lastForm()).isNotNull().isNotSameAs(before);
    }
}
