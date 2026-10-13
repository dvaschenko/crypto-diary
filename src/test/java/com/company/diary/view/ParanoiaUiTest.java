package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.vault.VaultService;
import com.company.diary.view.vault.ParanoidMode;
import com.company.diary.view.vault.ScreenKeyboard;
import com.company.diary.view.vault.SecretField;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextField;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class ParanoiaUiTest {

    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    com.company.diary.view.vault.VaultDialogs dialogs;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
    }

    @AfterEach
    void tearDown() {
        ParanoidMode.set(UI.getCurrent(), false);
        authenticator.end();
    }

    private static Button key(ScreenKeyboard keyboard, char ch) throws Exception {
        Method m = ScreenKeyboard.class.getDeclaredMethod("key", char.class);
        m.setAccessible(true);
        return (Button) m.invoke(keyboard, ch);
    }

    private static List<String> layout(ScreenKeyboard keyboard) {
        return keyboard.getChildren().findFirst().orElseThrow().getChildren()
                .map(c -> ((Button) c).getText()).toList();
    }

    @Test
    void screenKeyboardTypesAndReshufflesAfterEveryPress() throws Exception {
        TextField field = SecretField.create("pw", "pw");
        ScreenKeyboard keyboard = new ScreenKeyboard(field, Locale.ENGLISH, "shift", "layout", "back");
        List<String> before = layout(keyboard);
        key(keyboard, 'a').click();
        key(keyboard, '-').click();
        key(keyboard, '7').click();
        assertThat(field.getValue()).isEqualTo("a-7");
        assertThat(layout(keyboard)).containsExactlyInAnyOrderElementsOf(before).isNotEqualTo(before);
        keyboard.getChildren().skip(1).findFirst().orElseThrow().getChildren()
                .filter(c -> "vault-osk-backspace".equals(c.getId().orElse(null))).map(Button.class::cast)
                .findFirst().orElseThrow().click();
        assertThat(field.getValue()).isEqualTo("a-");
        keyboard.getChildren().skip(1).findFirst().orElseThrow().getChildren()
                .filter(c -> "vault-osk-layout".equals(c.getId().orElse(null))).map(Button.class::cast)
                .findFirst().orElseThrow().click();
        key(keyboard, 'ж').click();
        assertThat(field.getValue()).isEqualTo("a-ж");
    }

    @Test
    void paranoidUnlockTakesOnlyTheScreenKeyboard() throws Exception {
        ParanoidMode.set(UI.getCurrent(), true);
        com.vaadin.flow.component.dialog.Dialog dialog = dialogs.openUnlock(() -> {
        });
        TextField password = (TextField) io.jmix.flowui.component.UiComponentUtils
                .findComponent(dialog, "vault-password").orElseThrow();
        assertThat(password.isReadOnly()).isTrue();
        ScreenKeyboard keyboard = (ScreenKeyboard) io.jmix.flowui.component.UiComponentUtils
                .findComponent(dialog, "vault-osk").orElseThrow();
        assertThat(keyboard.isVisible()).isTrue();
    }
}
