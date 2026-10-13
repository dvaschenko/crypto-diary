package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.vault.VaultService;
import com.company.diary.view.entry.EntriesView;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.UI;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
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
class HideAllUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    com.company.diary.view.mood.MoodDialogs moodDialogs;
    @Autowired
    io.jmix.core.security.CurrentAuthentication currentAuthentication;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        cleanUp();
        vaultService.setup("Kx7#vQ2!mZp9@Lw4&rT".toCharArray());
    }

    @AfterEach
    void tearDown() {
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        vaultService.lock();
        jdbc.update("delete from USER_KEYS where USER_ID in (select ID from USER_ where USERNAME = 'admin')");
    }

    private MainView mainView() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntriesView.class).navigate();
        return UI.getCurrent().getChildren().filter(MainView.class::isInstance).map(MainView.class::cast)
                .findFirst().orElseThrow();
    }

    @Test
    void privacyScriptHidesAllAndActivityKeepsItOpen() {
        MainView main = mainView();
        assertThat(vaultService.isUnlocked()).isTrue();
        main.activity();
        assertThat(vaultService.isUnlocked()).isTrue();
        main.hideAll();
        assertThat(vaultService.isUnlocked()).isFalse();
        main.hideAll(); // twice is harmless
        main.activity(); // activity never opens anything
        assertThat(vaultService.isUnlocked()).isFalse();
    }

    @Test
    void hideAllClosesDialogsShowingDiaryContent() {
        MainView main = mainView();
        com.company.diary.view.mood.MoodCheckInForm form = moodDialogs.open(null, () -> {
        });
        com.vaadin.flow.component.dialog.Dialog dialog = (com.vaadin.flow.component.dialog.Dialog) form.getParent()
                .orElseThrow();
        assertThat(dialog.isOpened()).isTrue();
        main.hideAll();
        main.onVaultUiEvent(new com.company.diary.vault.VaultUiEvent(this,
                ((com.company.diary.entity.User) currentAuthentication.getUser()).getId(), true));
        assertThat(dialog.isOpened()).isFalse();
    }
}
