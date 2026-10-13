package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.MoodDoc;
import com.company.diary.vault.VaultService;
import com.company.diary.view.mood.MoodCheckInForm;
import com.company.diary.view.mood.MoodDialogs;
import com.company.diary.view.mood.MoodView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class MoodUiTest {

    static final String PW = "Kx7#vQ2!mZp9@Lw4&rT";

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    DiaryCache cache;
    @Autowired
    MoodDialogs moodDialogs;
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

    @SuppressWarnings("unchecked")
    private static <T extends Component> T c(Component root, String id) {
        return (T) UiComponentUtils.findComponent(root, id).orElseThrow(() -> new AssertionError("no " + id));
    }

    private static boolean has(Component root, String id) {
        return UiComponentUtils.findComponent(root, id).isPresent();
    }

    private int documents() {
        return jdbc.queryForObject("select count(*) from SEALED_DOCUMENT", Integer.class);
    }

    @Test
    void checkInWithBuiltInAndNewOwnTag() {
        MoodCheckInForm form = moodDialogs.open(null, () -> {
        });
        form.selectScore(4);
        this.<Button>c(form, "mood-tag-joy").click();
        this.<TextField>c(form, "mood-new-tag").setValue("скука");
        this.<Button>c(form, "mood-add-tag").click();
        assertThat(documents()).isZero(); // the new tag waits for the save
        this.<TextArea>c(form, "mood-note").setValue("ок");
        this.<Button>c(form, "mood-save").click();
        assertThat(cache.moods()).singleElement().satisfies(m -> {
            assertThat(m.getScore()).isEqualTo(4);
            assertThat(m.getNote()).isEqualTo("ок");
            assertThat(m.getTags()).hasSize(2).contains("joy");
        });
        assertThat(cache.tags()).singleElement().extracting(t -> t.getName()).isEqualTo("скука");
    }

    @Test
    void cancelledCheckInLeavesNoTag() {
        MoodCheckInForm form = moodDialogs.open(null, () -> {
        });
        this.<TextField>c(form, "mood-new-tag").setValue("опечаткаа");
        this.<Button>c(form, "mood-add-tag").click();
        this.<Button>c(form, "mood-cancel").click();
        assertThat(documents()).isZero();
    }

    @Test
    void blindCheckIn() {
        vaultService.lock();
        MoodCheckInForm form = moodDialogs.open(null, () -> {
        });
        assertThat(has(form, "mood-blind-note")).isTrue();
        form.selectScore(2);
        this.<Button>c(form, "mood-tag-anxiety").click();
        this.<Button>c(form, "mood-save").click();
        assertThat(documents()).isEqualTo(1);
        vaultService.unlock(PW.toCharArray());
        assertThat(cache.moods()).singleElement().extracting(MoodDoc::getScore).isEqualTo(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void moodViewShowsChartsWhenOpenAndNothingWhenHidden() throws Exception {
        vaultService.unlock(PW.toCharArray());
        MoodCheckInForm form = moodDialogs.open(null, () -> {
        });
        form.selectScore(5);
        form.save();
        viewNavigators.view(UiTestUtils.getCurrentView(), MoodView.class).navigate();
        MoodView view = UiTestUtils.getCurrentView();
        Method daily = MoodView.class.getDeclaredMethod("dailyItems");
        daily.setAccessible(true);
        assertThat((List<?>) daily.invoke(view)).hasSize(30);
        Method checkIns = MoodView.class.getDeclaredMethod("checkIns");
        checkIns.setAccessible(true);
        assertThat((List<MoodDoc>) checkIns.invoke(view)).hasSize(1);

        vaultService.lock();
        viewNavigators.view(UiTestUtils.getCurrentView(), MoodView.class).navigate();
        View<?> hidden = UiTestUtils.getCurrentView();
        assertThat(has(hidden, "hidden-panel")).isTrue();
        assertThat(has(hidden, "checkInsGrid")).isFalse();
        assertThat(has(hidden, "hidden-new-mood")).isTrue();
    }
}
