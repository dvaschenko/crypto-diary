package com.company.diary.view.mood;

import com.company.diary.entity.Entry;
import com.company.diary.mood.MoodService;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dialog.Dialog;
import io.jmix.core.Messages;
import io.jmix.flowui.Notifications;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Opens the quick mood check-in dialog.
 */
@Component
public class MoodDialogs {

    private final MoodService moodService;
    private final VaultDialogs vaultDialogs;
    private final Messages messages;
    private final Notifications notifications;

    public MoodDialogs(final MoodService moodService, final VaultDialogs vaultDialogs, final Messages messages,
                       final Notifications notifications) {
        this.moodService = moodService;
        this.vaultDialogs = vaultDialogs;
        this.messages = messages;
        this.notifications = notifications;
    }

    /**
     * @param entry   entry to link the check-in to, or null
     * @param onSaved called after the check-in is saved and the dialog closed
     */
    public MoodCheckInForm open(@Nullable final Entry entry, final Runnable onSaved) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(messages.getMessage(MoodCheckInForm.GROUP, "checkIn.title"));
        MoodCheckInForm form = new MoodCheckInForm(moodService, vaultDialogs, messages, notifications, entry, () -> {
            dialog.close();
            onSaved.run();
        }, dialog::close);
        dialog.add(form);
        dialog.open();
        ComponentUtil.setData(UI.getCurrent(), MoodCheckInForm.class, form);
        return form;
    }

    /** The form opened last in this UI. For UI tests, where the dialog is opened by a button. */
    public MoodCheckInForm lastForm() {
        return ComponentUtil.getData(UI.getCurrent(), MoodCheckInForm.class);
    }
}
