package com.company.diary.listener;

import com.company.diary.entity.Entry;
import com.company.diary.entity.User;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.core.event.EntitySavingEvent;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Entries belong to whoever created them, for good.
 */
@Component
public class EntryOwnerListener {

    private final CurrentAuthentication currentAuthentication;

    public EntryOwnerListener(final CurrentAuthentication currentAuthentication) {
        this.currentAuthentication = currentAuthentication;
    }

    @EventListener
    public void onEntrySaving(final EntitySavingEvent<Entry> event) {
        if (event.isNewEntity() && event.getEntity().getOwner() == null) {
            event.getEntity().setOwner((User) currentAuthentication.getUser());
        }
    }

    @EventListener
    public void onEntryChanged(final EntityChangedEvent<Entry> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED && event.getChanges().isChanged("owner")) {
            throw new IllegalStateException("Entry owner cannot be changed");
        }
    }
}
