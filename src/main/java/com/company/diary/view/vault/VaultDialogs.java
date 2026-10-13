package com.company.diary.view.vault;

import com.company.diary.vault.PassphraseService;
import com.company.diary.vault.PasswordCheck;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultThrottledException;
import com.company.diary.vault.WrongVaultPasswordException;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.action.DialogAction;
import org.springframework.stereotype.Component;

/**
 * "Open diary", "Change secret password" and "Erase diary" dialogs. Setting the password first happens
 * in the welcome wizard.
 */
@Component
public class VaultDialogs {

    private static final String GROUP = "com.company.diary.view.vault";

    private final VaultService vaultService;
    private final PassphraseService passphraseService;
    private final Messages messages;
    private final Dialogs jmixDialogs;
    private final CurrentAuthentication currentAuthentication;

    public VaultDialogs(final VaultService vaultService, final PassphraseService passphraseService,
                        final Messages messages, final Dialogs jmixDialogs,
                        final CurrentAuthentication currentAuthentication) {
        this.vaultService = vaultService;
        this.passphraseService = passphraseService;
        this.messages = messages;
        this.jmixDialogs = jmixDialogs;
        this.currentAuthentication = currentAuthentication;
    }

    /** Runs {@code onOpened} once the diary is open: right away, after the password, or after the wizard. */
    public void ensureUnlocked(final Runnable onOpened) {
        if (vaultService.isUnlocked()) {
            onOpened.run();
        } else if (vaultService.hasVault()) {
            openUnlock(onOpened);
        } else {
            UI.getCurrent().navigate("welcome");
        }
    }

    public Dialog openUnlock(final Runnable onDone) {
        Dialog dialog = dialog(msg("unlock.header"));
        TextField password = SecretField.create(msg("unlock.password"), "vault-password");
        password.setHelperText(msg("noBrowserSave"));
        password.setWidth("22em");
        dialog.add(password);
        addScreenKeyboard(dialog, password);

        Button ok = new Button(msg("unlock.ok"), e -> {
            try {
                vaultService.unlock(password.getValue().toCharArray());
                password.clear();
                dialog.close();
                onDone.run();
            } catch (WrongVaultPasswordException ex) {
                password.clear();
                password.setInvalid(true);
                password.setErrorMessage(msg("unlock.wrong"));
            } catch (VaultThrottledException ex) {
                password.setInvalid(true);
                password.setErrorMessage(messages.formatMessage(GROUP, "unlock.throttled",
                        Math.max(1, ex.getRetryAfter().toSeconds())));
            }
        });
        ok.setId("vault-unlock-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ok.addClickShortcut(Key.ENTER);
        dialog.getFooter().add(cancel(dialog), ok);
        dialog.open();
        password.focus();
        return dialog;
    }

    public Dialog openChangePassword(final Runnable onDone) {
        Dialog dialog = dialog(msg("change.header"));
        TextField old = SecretField.create(msg("change.old"), "vault-old");
        TextField password = SecretField.create(msg("change.new"), "vault-new");
        TextField repeat = SecretField.create(msg("repeat"), "vault-repeat");
        VerticalLayout content = new VerticalLayout(old, password, repeat);
        content.setPadding(false);
        content.setWidth("24em");
        old.setWidthFull();
        password.setWidthFull();
        repeat.setWidthFull();
        password.addValueChangeListener(e -> {
            PasswordCheck check = passphraseService.check(e.getValue(), currentAuthentication.getLocale());
            password.setHelperText(check.strongEnough() ? msg("strength.ok") : msg("strength.weak"));
        });
        dialog.add(content);

        Button ok = new Button(msg("ok"), e -> {
            old.setInvalid(false);
            password.setInvalid(false);
            repeat.setInvalid(false);
            PasswordCheck check = passphraseService.check(password.getValue(), currentAuthentication.getLocale());
            if (!check.strongEnough()) {
                password.setInvalid(true);
                password.setErrorMessage(weakMessage(check));
            } else if (!password.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(msg("mismatch"));
            } else {
                try {
                    try {
                        vaultService.changePassword(old.getValue().toCharArray(),
                                password.getValue().toCharArray());
                    } catch (IllegalArgumentException ex) {
                        password.setInvalid(true);
                        password.setErrorMessage(msg("panic.same"));
                        return;
                    }
                    old.clear();
                    password.clear();
                    repeat.clear();
                    dialog.close();
                    onDone.run();
                } catch (WrongVaultPasswordException ex) {
                    old.clear();
                    old.setInvalid(true);
                    old.setErrorMessage(msg("unlock.wrong"));
                } catch (VaultThrottledException ex) {
                    old.setInvalid(true);
                    old.setErrorMessage(messages.formatMessage(GROUP, "unlock.throttled",
                            Math.max(1, ex.getRetryAfter().toSeconds())));
                }
            }
        });
        ok.setId("vault-change-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(cancel(dialog), ok);
        dialog.open();
        old.focus();
        return dialog;
    }

    /** Asks for the secret password and runs {@code action} with it (the action wipes it). */
    public Dialog askPassword(final String header, final java.util.function.Consumer<char[]> action,
                              final Runnable onDone) {
        Dialog dialog = dialog(header);
        TextField password = SecretField.create(msg("unlock.password"), "vault-confirm-password");
        password.setWidth("22em");
        dialog.add(password);
        addScreenKeyboard(dialog, password);
        Button ok = new Button(msg("ok"), e -> {
            try {
                action.accept(password.getValue().toCharArray());
                password.clear();
                dialog.close();
                onDone.run();
            } catch (WrongVaultPasswordException ex) {
                password.clear();
                password.setInvalid(true);
                password.setErrorMessage(msg("unlock.wrong"));
            } catch (VaultThrottledException ex) {
                password.setInvalid(true);
                password.setErrorMessage(messages.formatMessage(GROUP, "unlock.throttled",
                        Math.max(1, ex.getRetryAfter().toSeconds())));
            }
        });
        ok.setId("vault-confirm-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ok.addClickShortcut(Key.ENTER);
        dialog.getFooter().add(cancel(dialog), ok);
        dialog.open();
        password.focus();
        return dialog;
    }

    /** The panic password: needs the real one; the two must differ. */
    public Dialog openPanic(final Runnable onDone) {
        Dialog dialog = dialog(msg("panic.header"));
        TextField real = SecretField.create(msg("change.old"), "vault-panic-real");
        TextField panic = SecretField.create(msg("panic.password"), "vault-panic");
        TextField repeat = SecretField.create(msg("repeat"), "vault-panic-repeat");
        VerticalLayout content = new VerticalLayout(new com.vaadin.flow.component.html.Paragraph(msg("panic.text")),
                real, panic, repeat);
        content.setPadding(false);
        content.setWidth("28em");
        real.setWidthFull();
        panic.setWidthFull();
        repeat.setWidthFull();
        dialog.add(content);
        Button ok = new Button(msg("ok"), e -> {
            real.setInvalid(false);
            panic.setInvalid(false);
            repeat.setInvalid(false);
            if (panic.getValue().isEmpty()) {
                panic.setInvalid(true);
                panic.setErrorMessage(msg("panic.empty"));
            } else if (!panic.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(msg("mismatch"));
            } else {
                try {
                    vaultService.setPanicPassword(real.getValue().toCharArray(), panic.getValue().toCharArray());
                    real.clear();
                    panic.clear();
                    repeat.clear();
                    dialog.close();
                    onDone.run();
                } catch (WrongVaultPasswordException ex) {
                    real.clear();
                    real.setInvalid(true);
                    real.setErrorMessage(msg("unlock.wrong"));
                } catch (VaultThrottledException ex) {
                    real.setInvalid(true);
                    real.setErrorMessage(messages.formatMessage(GROUP, "unlock.throttled",
                            Math.max(1, ex.getRetryAfter().toSeconds())));
                } catch (IllegalArgumentException ex) {
                    panic.setInvalid(true);
                    panic.setErrorMessage(msg("panic.same"));
                }
            }
        });
        ok.setId("vault-panic-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(cancel(dialog), ok);
        dialog.open();
        real.focus();
        return dialog;
    }

    /** Two steps: a confirmation, then the word "ERASE" typed by hand. */
    public void openErase(final Runnable onDone) {
        jmixDialogs.createOptionDialog()
                .withHeader(msg("erase.header"))
                .withText(msg("erase.text"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> openEraseWord(onDone)),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    public String weakMessage(final PasswordCheck check) {
        String base = messages.formatMessage(GROUP, "strength.tooWeak", Math.round(check.entropyBits()),
                Math.round(PassphraseService.MIN_BITS));
        return check.hint().isBlank() ? base : base + " " + check.hint();
    }

    private Dialog openEraseWord(final Runnable onDone) {
        Dialog dialog = dialog(msg("erase.header"));
        TextField word = new TextField(messages.formatMessage(GROUP, "erase.typeWord", msg("erase.word")));
        word.setId("vault-erase-word");
        word.setWidth("24em");
        word.setValueChangeMode(ValueChangeMode.EAGER);
        dialog.add(word);
        Button ok = new Button(msg("erase.ok"), e -> {
            vaultService.erase();
            dialog.close();
            onDone.run();
        });
        ok.setId("vault-erase-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_PRIMARY);
        ok.setEnabled(false);
        word.addValueChangeListener(e -> ok.setEnabled(e.getValue().strip().equals(msg("erase.word"))));
        dialog.getFooter().add(cancel(dialog), ok);
        dialog.open();
        word.focus();
        return dialog;
    }

    /**
     * In "full paranoid" mode the keyboard is shown and the field takes no typing; otherwise it is a button away.
     */
    private void addScreenKeyboard(final Dialog dialog, final TextField password) {
        ScreenKeyboard keyboard = new ScreenKeyboard(password, currentAuthentication.getLocale(), msg("osk.shift"),
                msg("osk.layout"), msg("osk.backspace"));
        boolean paranoid = ParanoidMode.isOn();
        keyboard.setVisible(paranoid);
        password.setReadOnly(paranoid);
        Button toggle = new Button(msg("osk.toggle"), e -> keyboard.setVisible(!keyboard.isVisible()));
        toggle.setId("vault-osk-toggle");
        toggle.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        dialog.add(toggle, keyboard);
    }

    private static Dialog dialog(final String header) {
        Dialog dialog = com.company.diary.view.common.HideWithDiary.register(new Dialog());
        dialog.setHeaderTitle(header);
        // a stray click outside must not throw away what was typed
        dialog.setCloseOnOutsideClick(false);
        return dialog;
    }

    private Button cancel(final Dialog dialog) {
        return new Button(msg("cancel"), e -> dialog.close());
    }

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
