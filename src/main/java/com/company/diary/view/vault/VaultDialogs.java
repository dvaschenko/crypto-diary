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
import io.jmix.core.Messages;
import org.springframework.stereotype.Component;

/**
 * "Set secret password" and "Open diary" dialogs.
 */
@Component
public class VaultDialogs {

    private static final String GROUP = "com.company.diary.view.vault";

    private final VaultService vaultService;
    private final Messages messages;

    public VaultDialogs(final VaultService vaultService, final Messages messages) {
        this.vaultService = vaultService;
        this.messages = messages;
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

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
