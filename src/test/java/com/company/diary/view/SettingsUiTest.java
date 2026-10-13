package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.EmotionTag;
import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultService;
import com.company.diary.view.settings.SettingsView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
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
class SettingsUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    MoodService moodService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    io.jmix.core.Messages messages;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        cleanUp();
    }

    @AfterEach
    void tearDown() {
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        vaultService.lock();
        String admin = "(select ID from USER_ where USERNAME = 'admin')";
        jdbc.update("delete from EMOTION_TAG where NAME like 'set-%' and OWNER_ID in " + admin);
        if (vaultService.hasVault()) {
            vaultService.reset();
        }
    }

    private SettingsView open() {
        viewNavigators.view(UiTestUtils.getCurrentView(), SettingsView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    private Dialog openedDialog() {
        // dialogs attach themselves to the UI right before the response to the browser
        UI.getCurrent().getInternals().getStateTree().runExecutionsBeforeClientResponse();
        return UI.getCurrent().getChildren().filter(c -> c instanceof Dialog d && d.isOpened())
                .map(Dialog.class::cast).reduce((a, b) -> b).orElseThrow(() -> new AssertionError("no dialog: "
                        + UI.getCurrent().getChildren().map(c -> c.getClass().getName()).toList()));
    }

    /** Like UiComponentUtils.findComponent, but also looks into dialog header/footer slots (virtual children). */
    @SuppressWarnings("unchecked")
    private <T extends Component> T find(Component root, String id) {
        return (T) findIn(root.getElement(), id).orElseThrow(() -> new AssertionError("no " + id));
    }

    private java.util.Optional<Component> findIn(com.vaadin.flow.dom.Element element, String id) {
        if (id.equals(element.getAttribute("id"))) {
            return element.getComponent();
        }
        java.util.List<com.vaadin.flow.dom.Element> next = new java.util.ArrayList<>(element.getChildren().toList());
        if (element.getNode().hasFeature(com.vaadin.flow.internal.nodefeature.VirtualChildrenList.class)) {
            element.getNode().getFeature(com.vaadin.flow.internal.nodefeature.VirtualChildrenList.class)
                    .forEachChild(n -> next.add(com.vaadin.flow.dom.Element.get(n)));
        }
        for (com.vaadin.flow.dom.Element child : next) {
            java.util.Optional<Component> found = findIn(child, id);
            if (found.isPresent()) {
                return found;
            }
        }
        return java.util.Optional.empty();
    }

    @Test
    void withoutVaultOnlySetupVisible() {
        SettingsView view = open();
        assertThat(UiTestUtils.<Button>getComponent(view, "setupButton").isVisible()).isTrue();
        assertThat(UiTestUtils.<Button>getComponent(view, "changeButton").isVisible()).isFalse();
        assertThat(UiTestUtils.<Button>getComponent(view, "resetButton").isVisible()).isFalse();
    }

    @Test
    void changePasswordKeepsVaultOpen() {
        vaultService.setup("old".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "changeButton").click();
        Dialog d = openedDialog();
        ((PasswordField) find(d, "vault-old")).setValue("old");
        ((PasswordField) find(d, "vault-new")).setValue("new");
        ((PasswordField) find(d, "vault-repeat")).setValue("new");
        ((Button) find(d, "vault-change-ok")).click();
        assertThat(d.isOpened()).isFalse();
        assertThat(vaultService.isUnlocked()).isTrue();
        vaultService.lock();
        vaultService.unlock("new".toCharArray());
        assertThat(vaultService.isUnlocked()).isTrue();
    }

    @Test
    void changePasswordWrongOldShowsError() {
        vaultService.setup("old".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "changeButton").click();
        Dialog d = openedDialog();
        ((PasswordField) find(d, "vault-old")).setValue("bad");
        ((PasswordField) find(d, "vault-new")).setValue("new");
        ((PasswordField) find(d, "vault-repeat")).setValue("new");
        ((Button) find(d, "vault-change-ok")).click();
        assertThat(d.isOpened()).isTrue();
        assertThat(((PasswordField) find(d, "vault-old")).isInvalid()).isTrue();
        vaultService.lock();
        vaultService.unlock("old".toCharArray());
    }

    @Test
    void changePasswordMismatchShowsError() {
        vaultService.setup("old".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "changeButton").click();
        Dialog d = openedDialog();
        ((PasswordField) find(d, "vault-old")).setValue("old");
        ((PasswordField) find(d, "vault-new")).setValue("new");
        ((PasswordField) find(d, "vault-repeat")).setValue("other");
        ((Button) find(d, "vault-change-ok")).click();
        assertThat(d.isOpened()).isTrue();
        assertThat(((PasswordField) find(d, "vault-repeat")).isInvalid()).isTrue();
    }

    @Test
    void resetNeedsTypedWord() {
        vaultService.setup("pw".toCharArray());
        SettingsView view = open();
        UiTestUtils.<Button>getComponent(view, "resetButton").click();
        // first confirmation: Jmix option dialog — click its "yes"
        Dialog first = openedDialog();
        ((Button) find(first, "yes")).click();
        Dialog second = openedDialog();
        Button ok = find(second, "vault-reset-ok");
        assertThat(ok.isEnabled()).isFalse();
        ((TextField) find(second, "vault-reset-word")).setValue("нет");
        assertThat(ok.isEnabled()).isFalse();
        ((TextField) find(second, "vault-reset-word")).setValue(messages.getMessage("com.company.diary.view.vault", "reset.word"));
        assertThat(ok.isEnabled()).isTrue();
        ok.click();
        assertThat(vaultService.hasVault()).isFalse();
        assertThat(UiTestUtils.<Button>getComponent(view, "setupButton").isVisible()).isTrue();
    }

    @Test
    void ownTagsRenameAndDelete() {
        EmotionTag t = moodService.findOrCreateTag("set-скукаа").orElseThrow();
        SettingsView view = open();
        assertThat(view.tags()).extracting(EmotionTag::getName).contains("set-скукаа");
        view.renameTag(t, "set-скука");
        assertThat(view.tags()).extracting(EmotionTag::getName).contains("set-скука").doesNotContain("set-скукаа");
        view.renameTag(view.tags().stream().filter(x -> x.getName().equals("set-скука")).findFirst().orElseThrow(),
                "Радость"); // refused, notification shown, nothing changes
        assertThat(view.tags()).extracting(EmotionTag::getName).contains("set-скука");
        view.deleteTagConfirmed(view.tags().stream().filter(x -> x.getName().equals("set-скука")).findFirst()
                .orElseThrow());
        assertThat(view.tags()).extracting(EmotionTag::getName).doesNotContain("set-скука");
    }

    @Test
    void exportButtonExists() {
        SettingsView view = open();
        assertThat(UiTestUtils.<Button>getComponent(view, "exportButton").isEnabled()).isTrue();
    }
}
