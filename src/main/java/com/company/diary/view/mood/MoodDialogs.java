package com.company.diary.view.mood;

import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultService;
import com.vaadin.flow.component.dialog.Dialog;
import io.jmix.core.Messages;
import io.jmix.flowui.Notifications;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Opens the "How am I now" dialog, open or blind.
 */
@Component
public class MoodDialogs {

    private final MoodService moodService;
    private final VaultService vaultService;
    private final Messages messages;
    private final Notifications notifications;

    public MoodDialogs(final MoodService moodService, final VaultService vaultService, final Messages messages,
                       final Notifications notifications) {
        this.moodService = moodService;
        this.vaultService = vaultService;
        this.messages = messages;
        this.notifications = notifications;
    }

    /**
     * @param entryId entry to link the check-in to, or null
     * @param onSaved called after the check-in is saved and the dialog closed
     */
    public MoodCheckInForm open(@Nullable final UUID entryId, final Runnable onSaved) {
        Dialog dialog = com.company.diary.view.common.HideWithDiary.register(new Dialog());
        dialog.setHeaderTitle(messages.getMessage(MoodCheckInForm.GROUP, "checkIn.title"));
        dialog.setCloseOnOutsideClick(false);
        MoodCheckInForm form = new MoodCheckInForm(moodService, messages, notifications, !vaultService.isUnlocked(),
                entryId, () -> {
            dialog.close();
            onSaved.run();
        }, dialog::close);
        dialog.add(form);
        dialog.open();
        return form;
    }
}
