package com.company.diary.listener;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import com.company.diary.practice.PracticeTemplateInvalidException;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.core.event.EntitySavingEvent;
import io.jmix.core.security.CurrentAuthentication;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * User templates belong to their author and must be usable: a name, at least one active column,
 * and a positive row count when it is fixed. Built-in templates come only from migrations.
 */
@Component
public class PracticeTemplateListener {

    private final CurrentAuthentication currentAuthentication;

    /** The current transaction's persistence context: sees columns saved in the same SaveContext. */
    @PersistenceContext
    private EntityManager entityManager;

    public PracticeTemplateListener(final CurrentAuthentication currentAuthentication) {
        this.currentAuthentication = currentAuthentication;
    }

    @EventListener
    public void onTemplateSaving(final EntitySavingEvent<PracticeTemplate> event) {
        PracticeTemplate template = event.getEntity();
        if (Boolean.TRUE.equals(template.getBuiltIn())) {
            return;
        }
        if (event.isNewEntity() && template.getOwner() == null) {
            template.setOwner((User) currentAuthentication.getUser());
        }
        if (template.getName() == null || template.getName().isBlank()) {
            throw new PracticeTemplateInvalidException("template.noName");
        }
        if (template.getRowCount() != null
                && (template.getRowCount() <= 0 || template.getRowCount() > PracticeTemplate.MAX_ROWS)) {
            throw new PracticeTemplateInvalidException("template.badRows");
        }
    }

    @EventListener
    public void onTemplateChanged(final EntityChangedEvent<PracticeTemplate> event) {
        if (event.getType() == EntityChangedEvent.Type.UPDATED
                && (event.getChanges().isChanged("owner") || event.getChanges().isChanged("builtIn"))) {
            throw new IllegalStateException("Template owner and built-in flag cannot be changed");
        }
        if (event.getType() != EntityChangedEvent.Type.DELETED) {
            requireActiveColumn((UUID) event.getEntityId().getValue());
        }
    }

    @EventListener
    public void onColumnChanged(final EntityChangedEvent<PracticeColumn> event) {
        if (event.getType() == EntityChangedEvent.Type.DELETED) {
            return;
        }
        PracticeColumn column = entityManager.find(PracticeColumn.class, event.getEntityId().getValue());
        if (column != null) {
            requireActiveColumn(column.getTemplate().getId());
        }
    }

    private void requireActiveColumn(final UUID templateId) {
        PracticeTemplate template = entityManager.find(PracticeTemplate.class, templateId);
        if (template == null || Boolean.TRUE.equals(template.getBuiltIn())) {
            return;
        }
        Long active = entityManager.createQuery(
                        "select count(c) from PracticeColumn c where c.template.id = :id and c.archived = false",
                        Long.class)
                .setParameter("id", templateId)
                .getSingleResult();
        if (active == 0) {
            throw new PracticeTemplateInvalidException("template.noColumns");
        }
    }
}
