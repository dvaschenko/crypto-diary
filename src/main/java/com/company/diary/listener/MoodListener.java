package com.company.diary.listener;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.SecretText;
import com.company.diary.entity.User;
import com.company.diary.mood.MoodInvalidException;
import com.company.diary.vault.VaultService;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.core.event.EntitySavingEvent;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Check-ins and own tags: owner set once, values checked, a locked note never reaches the database as plaintext.
 */
@Component
public class MoodListener {

    public static final int MAX_TAG_NAME = 64;

    private final CurrentAuthentication currentAuthentication;
    private final VaultService vaultService;

    public MoodListener(final CurrentAuthentication currentAuthentication, final VaultService vaultService) {
        this.currentAuthentication = currentAuthentication;
        this.vaultService = vaultService;
    }

    @EventListener
    public void onCheckInSaving(final EntitySavingEvent<MoodCheckIn> event) {
        MoodCheckIn checkIn = event.getEntity();
        if (event.isNewEntity() && checkIn.getOwner() == null) {
            checkIn.setOwner((User) currentAuthentication.getUser());
        }
        Integer score = checkIn.getScore();
        if (score == null || score < 1 || score > 5) {
            throw new MoodInvalidException("Score must be 1..5: " + score);
        }
        SecretText note = checkIn.getNote();
        if (Boolean.TRUE.equals(note.getLost())) {
            return;
        }
        if (Boolean.TRUE.equals(note.getLocked())) {
            if (note.getPlain() != null) {
                vaultService.seal(note, note.getPlain(), vaultService.moodAad(checkIn));
            }
            if (note.getCipher() == null) {
                throw new IllegalStateException("Locked note without ciphertext: " + checkIn.getId());
            }
        } else {
            note.setCipher(null);
            note.setNonce(null);
        }
    }

    @EventListener
    public void onTagSaving(final EntitySavingEvent<EmotionTag> event) {
        EmotionTag tag = event.getEntity();
        if (event.isNewEntity() && tag.getOwner() == null && tag.getCode() == null) {
            tag.setOwner((User) currentAuthentication.getUser());
        }
        if (tag.getOwner() != null) {
            String name = tag.getName() == null ? "" : tag.getName().strip();
            if (name.isEmpty() || name.length() > MAX_TAG_NAME) {
                throw new MoodInvalidException("Tag name must be 1.." + MAX_TAG_NAME + " characters");
            }
            tag.setName(name);
        }
    }

    @EventListener
    public void onCheckInChanged(final EntityChangedEvent<MoodCheckIn> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED && event.getChanges().isChanged("owner")) {
            throw new IllegalStateException("Check-in owner cannot be changed");
        }
    }

    @EventListener
    public void onTagChanged(final EntityChangedEvent<EmotionTag> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED && event.getChanges().isChanged("owner")) {
            throw new IllegalStateException("Tag owner cannot be changed");
        }
    }
}
