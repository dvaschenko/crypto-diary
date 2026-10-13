package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.vault.VaultService;
import com.company.diary.view.welcome.WelcomeView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.TextField;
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
class WelcomeUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    JdbcTemplate jdbc;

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
        jdbc.update("delete from USER_KEYS where USER_ID in (select ID from USER_ where USERNAME = 'admin')");
    }

    private WelcomeView open() {
        viewNavigators.view(UiTestUtils.getCurrentView(), WelcomeView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    private <T extends com.vaadin.flow.component.Component> T c(WelcomeView view, String id) {
        return UiTestUtils.getComponent(view, id);
    }

    @Test
    void generatedPhraseMustBeTypedBackExactly() {
        WelcomeView view = open();
        this.<Button>c(view, "welcome-start").click();
        String phrase = this.<Div>c(view, "welcome-phrase").getText();
        assertThat(phrase.split("-")).hasSize(6);
        this.<Button>c(view, "welcome-regenerate").click();
        String other = this.<Div>c(view, "welcome-phrase").getText();
        assertThat(other).isNotEqualTo(phrase);
        this.<Button>c(view, "welcome-next").click();

        TextField recall = c(view, "welcome-recall");
        assertThat(recall.getElement().getAttribute("type")).isNull(); // not a password input
        assertThat(recall.getElement().getAttribute("autocomplete")).isEqualTo("off");
        recall.setValue("wrong words");
        this.<Button>c(view, "welcome-recall-check").click();
        assertThat(recall.isInvalid()).isTrue();
        recall.setValue(other.replace('-', ' '));
        this.<Button>c(view, "welcome-recall-check").click();
        assertThat(recall.isInvalid()).isTrue(); // right words, wrong separators
        recall.setValue(other);
        this.<Button>c(view, "welcome-recall-check").click();

        Button finish = c(view, "welcome-finish");
        assertThat(finish.isEnabled()).isFalse();
        this.<Checkbox>c(view, "welcome-understand").setValue(true);
        finish.click();
        assertThat(vaultService.hasVault()).isTrue();
        assertThat(vaultService.isUnlocked()).isTrue();
        vaultService.lock();
        vaultService.unlock(other.toCharArray());
        assertThat(vaultService.isUnlocked()).isTrue();
    }

    @Test
    void weakOwnPasswordRejectedStrongAccepted() {
        WelcomeView view = open();
        this.<Button>c(view, "welcome-start").click();
        this.<Button>c(view, "welcome-own").click();
        TextField password = c(view, "welcome-own-password");
        TextField repeat = c(view, "welcome-own-repeat");
        password.setValue("password123");
        repeat.setValue("password123");
        this.<Button>c(view, "welcome-own-next").click();
        assertThat(password.isInvalid()).isTrue();
        assertThat(vaultService.hasVault()).isFalse();

        String strong = "Kx7#vQ2!mZp9@Lw4&rT";
        password.setValue(strong);
        repeat.setValue(strong);
        this.<Button>c(view, "welcome-own-next").click();
        this.<Checkbox>c(view, "welcome-understand").setValue(true);
        this.<Button>c(view, "welcome-finish").click();
        vaultService.lock();
        vaultService.unlock(strong.toCharArray());
        assertThat(vaultService.isUnlocked()).isTrue();
    }
}
