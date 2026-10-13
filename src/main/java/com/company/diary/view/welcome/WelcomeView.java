package com.company.diary.view.welcome;

import com.company.diary.vault.PassphraseService;
import com.company.diary.vault.PasswordCheck;
import com.company.diary.vault.VaultService;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.SecretField;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Locale;

/**
 * First login: the secret password. A generated six-word phrase by default (or an own password no weaker),
 * typed back from memory, then the "nobody can restore it" warning. We advise not to write it down.
 */
@Route(value = "welcome", layout = MainView.class)
@ViewController(id = "Welcome")
@ViewDescriptor(path = "welcome-view.xml")
public class WelcomeView extends StandardView {

    @ViewComponent
    private VerticalLayout stepBox;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private PassphraseService passphraseService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private Messages messages;
    @Autowired
    private CurrentAuthentication currentAuthentication;

    private String phrase;
    private String ownPassword;

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        if (vaultService.hasVault()) {
            getUI().ifPresent(ui -> ui.navigate("entries"));
            return;
        }
        showIntro();
    }

    private void showIntro() {
        Button start = primary(message("intro.start"), "welcome-start", this::showPhrase);
        step(new H2(message("intro.header")),
                new Paragraph(message("intro.what")),
                new Paragraph(message("intro.noRestore")),
                new Paragraph(message("intro.noPaper")),
                start);
    }

    private void showPhrase() {
        ownPassword = null;
        if (phrase == null) {
            phrase = passphraseService.generate(locale());
        }
        Div phraseBox = new Div();
        phraseBox.setId("welcome-phrase");
        phraseBox.addClassName("diary-phrase");
        phraseBox.setText(phrase);
        Button other = new Button(message("phrase.other"), e -> {
            phrase = passphraseService.generate(locale());
            phraseBox.setText(phrase);
        });
        other.setId("welcome-regenerate");
        Button own = new Button(message("phrase.own"), e -> showOwn());
        own.setId("welcome-own");
        own.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        step(new H2(message("phrase.header")),
                new Paragraph(message("phrase.text")),
                phraseBox,
                new Paragraph(message("phrase.remember")),
                new HorizontalLayout(other, own),
                primary(message("next"), "welcome-next", this::showRecall));
    }

    private void showOwn() {
        TextField password = SecretField.create(message("own.password"), "welcome-own-password");
        TextField repeat = SecretField.create(message("own.repeat"), "welcome-own-repeat");
        password.setWidthFull();
        repeat.setWidthFull();
        Span strength = new Span();
        strength.setId("welcome-strength");
        password.addValueChangeListener(e -> {
            PasswordCheck check = passphraseService.check(e.getValue(), locale());
            strength.setText(check.strongEnough() ? message("own.strong")
                    : e.getValue().isEmpty() ? "" : vaultDialogs.weakMessage(check));
        });
        Button back = new Button(message("own.back"), e -> showPhrase());
        back.setId("welcome-back");
        back.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Button next = primary(message("next"), "welcome-own-next", () -> {
            PasswordCheck check = passphraseService.check(password.getValue(), locale());
            password.setInvalid(false);
            repeat.setInvalid(false);
            if (!check.strongEnough()) {
                password.setInvalid(true);
                password.setErrorMessage(vaultDialogs.weakMessage(check));
            } else if (!password.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(message("own.mismatch"));
            } else {
                ownPassword = password.getValue();
                password.clear();
                repeat.clear();
                showConfirm();
            }
        });
        step(new H2(message("own.header")),
                new Paragraph(message("own.text")),
                password, strength, repeat,
                new HorizontalLayout(back, next));
        password.focus();
    }

    private void showRecall() {
        TextField recall = SecretField.create(message("recall.field"), "welcome-recall");
        recall.setWidthFull();
        recall.setHelperText(message("recall.hint"));
        Button again = new Button(message("recall.again"), e -> showPhrase());
        again.setId("welcome-show-again");
        again.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Button check = primary(message("recall.check"), "welcome-recall-check", () -> {
            String typed = recall.getValue().strip();
            if (typed.equals(phrase)) {
                recall.clear();
                showConfirm();
            } else {
                recall.setInvalid(true);
                // the diary opens only with the exact phrase: teach the separators right away
                recall.setErrorMessage(message(sameWords(typed, phrase) ? "recall.separators" : "recall.wrong"));
            }
        });
        check.addClickShortcut(Key.ENTER);
        step(new H2(message("recall.header")),
                new Paragraph(message("recall.text")),
                recall,
                new HorizontalLayout(again, check));
        recall.focus();
    }

    private void showConfirm() {
        boolean generated = ownPassword == null;
        Paragraph warning = new Paragraph(message(generated ? "confirm.generated" : "confirm.own"));
        warning.addClassName("diary-warning");
        Checkbox understand = new Checkbox(message("confirm.understand"));
        understand.setId("welcome-understand");
        Button finish = primary(message("confirm.finish"), "welcome-finish", this::finish);
        finish.setEnabled(false);
        understand.addValueChangeListener(e -> finish.setEnabled(e.getValue()));
        step(new H2(message("confirm.header")), warning, new Paragraph(message("confirm.noPaper")), understand,
                finish);
    }

    private void finish() {
        String password = ownPassword != null ? ownPassword : phrase;
        vaultService.setup(password.toCharArray());
        phrase = null;
        ownPassword = null;
        getUI().ifPresent(ui -> ui.navigate("entries"));
    }

    /** Words match ignoring case, letter ё/е and how they are separated (spaces, hyphens). */
    static boolean sameWords(final String typed, final String phrase) {
        return normalize(typed).equals(normalize(phrase));
    }

    private static String normalize(final String s) {
        return s == null ? "" : s.strip().toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[\\s,;-]+", "-");
    }

    private void step(final Component... components) {
        stepBox.removeAll();
        stepBox.add(components);
    }

    private Button primary(final String text, final String id, final Runnable action) {
        Button button = new Button(text, e -> action.run());
        button.setId(id);
        button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        return button;
    }

    private Locale locale() {
        return currentAuthentication.getLocale();
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }
}
