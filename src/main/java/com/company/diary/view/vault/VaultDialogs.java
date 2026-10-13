package com.company.diary.view.vault;

import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultThrottledException;
import com.company.diary.vault.WrongVaultPasswordException;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.action.DialogAction;
import org.springframework.stereotype.Component;

/**
 * "Set secret password" and "Open diary" dialogs.
 */
@Component
public class VaultDialogs {

    private static final String GROUP = "com.company.diary.view.vault";

    private final VaultService vaultService;
    private final Messages messages;
    private final Dialogs jmixDialogs;

    public VaultDialogs(final VaultService vaultService, final Messages messages, final Dialogs jmixDialogs) {
        this.vaultService = vaultService;
        this.messages = messages;
        this.jmixDialogs = jmixDialogs;
    }

    public void ensureUnlocked(final Runnable onUnlocked) {
        if (vaultService.isUnlocked()) {
            onUnlocked.run();
        } else if (vaultService.hasVault()) {
            openUnlock(onUnlocked);
        } else {
            openSetup(onUnlocked);
        }
    }

    public void openSetup(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("setup.header"));
        PasswordField password = new PasswordField(msg("setup.password"));
        password.setHelperText(msg("setup.hint"));
        password.setWidthFull();
        PasswordField repeat = new PasswordField(msg("setup.repeat"));
        repeat.setWidthFull();
        Checkbox understand = new Checkbox(msg("setup.understand"));
        VerticalLayout content = new VerticalLayout(password, repeat, understand);
        content.setPadding(false);
        content.setWidth("24em");
        dialog.add(content);

        Button ok = new Button(msg("ok"), e -> {
            if (password.getValue().isEmpty()) {
                password.setInvalid(true);
                password.setErrorMessage(msg("setup.empty"));
            } else if (!password.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(msg("setup.mismatch"));
            } else {
                vaultService.setup(password.getValue().toCharArray());
                password.clear();
                repeat.clear();
                dialog.close();
                onDone.run();
            }
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ok.setEnabled(false);
        understand.addValueChangeListener(e -> ok.setEnabled(e.getValue()));
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        password.focus();
    }

    public void openUnlock(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("unlock.header"));
        PasswordField password = new PasswordField(msg("setup.password"));
        password.setWidth("20em");
        dialog.add(password);

        Button ok = new Button(msg("ok"), e -> {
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
                password.setErrorMessage(String.format(msg("unlock.throttled"),
                        Math.max(1, ex.getRetryAfter().toSeconds())));
            }
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ok.addClickShortcut(Key.ENTER);
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        password.focus();
    }

    public void openChangePassword(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("change.header"));
        PasswordField old = new PasswordField(msg("change.old"));
        old.setId("vault-old");
        PasswordField password = new PasswordField(msg("change.new"));
        password.setId("vault-new");
        PasswordField repeat = new PasswordField(msg("setup.repeat"));
        repeat.setId("vault-repeat");
        VerticalLayout content = new VerticalLayout(old, password, repeat);
        content.setPadding(false);
        content.setWidth("24em");
        content.getChildren().forEach(c -> ((PasswordField) c).setWidthFull());
        dialog.add(content);

        Button ok = new Button(msg("ok"), e -> {
            old.setInvalid(false);
            repeat.setInvalid(false);
            if (password.getValue().isEmpty()) {
                password.setInvalid(true);
                password.setErrorMessage(msg("setup.empty"));
            } else if (!password.getValue().equals(repeat.getValue())) {
                repeat.setInvalid(true);
                repeat.setErrorMessage(msg("setup.mismatch"));
            } else {
                try {
                    vaultService.changePassword(old.getValue().toCharArray(), password.getValue().toCharArray());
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
                    old.setErrorMessage(String.format(msg("unlock.throttled"),
                            Math.max(1, ex.getRetryAfter().toSeconds())));
                }
            }
        });
        ok.setId("vault-change-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        old.focus();
    }

    public void openReset(final Runnable onDone) {
        jmixDialogs.createOptionDialog()
                .withHeader(msg("reset.header"))
                .withText(msg("reset.text"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> openResetWord(onDone)),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    private void openResetWord(final Runnable onDone) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(msg("reset.header"));
        TextField word = new TextField(String.format(msg("reset.typeWord"), msg("reset.word")));
        word.setId("vault-reset-word");
        word.setWidth("24em");
        word.setValueChangeMode(ValueChangeMode.EAGER);
        dialog.add(word);
        Button ok = new Button(msg("reset.ok"), e -> {
            vaultService.reset();
            dialog.close();
            onDone.run();
        });
        ok.setId("vault-reset-ok");
        ok.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_PRIMARY);
        ok.setEnabled(false);
        word.addValueChangeListener(e -> ok.setEnabled(e.getValue().strip().equals(msg("reset.word"))));
        dialog.getFooter().add(new Button(msg("cancel"), e -> dialog.close()), ok);
        dialog.open();
        word.focus();
    }

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
