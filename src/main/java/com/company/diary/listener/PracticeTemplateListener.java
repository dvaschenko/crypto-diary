package com.company.diary.listener;

import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.core.event.EntitySavingEvent;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * User templates belong to their author; built-in templates come only from migrations.
 */
@Component
public class PracticeTemplateListener {

    private final CurrentAuthentication currentAuthentication;

    public PracticeTemplateListener(final CurrentAuthentication currentAuthentication) {
        this.currentAuthentication = currentAuthentication;
    }

    @EventListener
    public void onTemplateSaving(final EntitySavingEvent<PracticeTemplate> event) {
        PracticeTemplate template = event.getEntity();
        if (event.isNewEntity() && template.getOwner() == null && !Boolean.TRUE.equals(template.getBuiltIn())) {
            template.setOwner((User) currentAuthentication.getUser());
        }
    }

    @EventListener
    public void onTemplateChanged(final EntityChangedEvent<PracticeTemplate> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED
                && (event.getChanges().isChanged("owner") || event.getChanges().isChanged("builtIn"))) {
            throw new IllegalStateException("Template owner and built-in flag cannot be changed");
        }
    }
}
