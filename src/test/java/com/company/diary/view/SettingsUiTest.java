package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.mood.MoodService;
import com.company.diary.mood.TagChoice;
import com.company.diary.vault.VaultService;
import com.company.diary.view.settings.SettingsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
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

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class SettingsUiTest {

    static final String PW = "Kx7#vQ2!mZp9@Lw4&rT";

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    MoodService moodService;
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

    private SettingsView open() {
        viewNavigators.view(UiTestUtils.getCurrentView(), SettingsView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Component> T c(Component root, String id) {
        return (T) UiComponentUtils.findComponent(root, id).orElseThrow(() -> new AssertionError("no " + id));
    }

    @SuppressWarnings("unchecked")
    private static List<TagChoice> tags(SettingsView view) throws Exception {
        Method m = SettingsView.class.getDeclaredMethod("tags");
        m.setAccessible(true);
        return (List<TagChoice>) m.invoke(view);
    }

    @Test
    void hiddenDiaryAllowsOnlySealedExport() {
        vaultService.lock();
        SettingsView view = open();
        assertThat(this.<Button>c(view, "exportSealedButton").isEnabled()).isTrue();
        assertThat(this.<Button>c(view, "exportReadableButton").isEnabled()).isFalse();
        assertThat(UiComponentUtils.findComponent(view, "purgeButton")).isEmpty();
        assertThat(UiComponentUtils.findComponent(view, "tagsGrid")).isEmpty();
    }

    @Test
    void ownTagsRenameRefusedForTakenNames() throws Exception {
        String key = moodService.findOrCreateTag("скукаа").orElseThrow();
        SettingsView view = open();
        assertThat(tags(view)).extracting(TagChoice::name).containsExactly("скукаа");
        Method rename = SettingsView.class.getDeclaredMethod("renameTag", TagChoice.class, String.class);
        rename.setAccessible(true);
        rename.invoke(view, tags(view).get(0), "скука");
        assertThat(tags(view)).extracting(TagChoice::name).containsExactly("скука");
        rename.invoke(view, tags(view).get(0), "Радость");
        assertThat(tags(view)).extracting(TagChoice::name).containsExactly("скука");
        assertThat(moodService.tagName(key)).isEqualTo("скука");
    }
}
