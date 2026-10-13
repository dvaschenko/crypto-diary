package com.company.diary.security;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.SealedDocument;
import com.company.diary.entity.User;
import io.jmix.core.EntityStates;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Write checks for row-level policies. Existing rows are checked against the owner stored
 * in the database, not against whatever the caller put into the instance (predicates run before the flush).
 */
@Component
public class DiaryOwnership {

    private final CurrentAuthentication currentAuthentication;
    private final EntityStates entityStates;
    private final JdbcTemplate jdbc;

    public DiaryOwnership(final CurrentAuthentication currentAuthentication, final EntityStates entityStates,
                          final JdbcTemplate jdbc) {
        this.currentAuthentication = currentAuthentication;
        this.entityStates = entityStates;
        this.jdbc = jdbc;
    }

    public boolean canWrite(final SealedDocument document) {
        UUID me = currentUserId();
        if (!entityStates.isNew(document)) {
            List<UUID> stored = jdbc.queryForList("select OWNER_ID from SEALED_DOCUMENT where ID = ?", UUID.class,
                    document.getId());
            if (!stored.isEmpty() && !stored.get(0).equals(me)) {
                return false;
            }
        }
        return document.getOwner() == null || Objects.equals(document.getOwner().getId(), me);
    }

    public boolean canWrite(final PracticeTemplate template) {
        if (Boolean.TRUE.equals(template.getBuiltIn())) {
            return false;
        }
        if (!entityStates.isNew(template) && storedTemplateExists(template.getId())
                && !canWriteStoredTemplate(template.getId())) {
            return false;
        }
        return template.getOwner() == null || Objects.equals(template.getOwner().getId(), currentUserId());
    }

    public boolean canWrite(final PracticeColumn column) {
        if (!entityStates.isNew(column)) {
            List<UUID> templateIds = jdbc.queryForList(
                    "select TEMPLATE_ID from PRACTICE_COLUMN where ID = ?", UUID.class, column.getId());
            if (!templateIds.isEmpty() && !canWriteStoredTemplate(templateIds.get(0))) {
                return false;
            }
        }
        PracticeTemplate template = column.getTemplate();
        if (template == null) {
            return true;
        }
        return storedTemplateExists(template.getId()) ? canWriteStoredTemplate(template.getId())
                : canWrite(template);
    }

    private boolean storedTemplateExists(final UUID templateId) {
        return !jdbc.queryForList("select ID from PRACTICE_TEMPLATE where ID = ?", UUID.class, templateId).isEmpty();
    }

    private boolean canWriteStoredTemplate(final UUID templateId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select OWNER_ID, BUILT_IN from PRACTICE_TEMPLATE where ID = ?", templateId);
        return !rows.isEmpty() && !Boolean.TRUE.equals(rows.get(0).get("BUILT_IN"))
                && currentUserId().equals(rows.get(0).get("OWNER_ID"));
    }

    private UUID currentUserId() {
        return ((User) currentAuthentication.getUser()).getId();
    }
}
