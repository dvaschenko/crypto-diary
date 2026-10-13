package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.Entry;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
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
 * in the database, not against whatever the caller put into the instance.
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

    public boolean canWrite(final Entry entry) {
        UUID me = currentUserId();
        if (!entityStates.isNew(entry)) {
            UUID stored = storedEntryOwner(entry.getId());
            if (stored != null && !stored.equals(me)) {
                return false;
            }
        }
        if (entry.getOwner() != null && !Objects.equals(entry.getOwner().getId(), me)) {
            return false;
        }
        return entry.getTemplate() == null || canUseTemplate(entry.getId(), entry.getTemplate().getId());
    }

    /**
     * A template may be attached only if it is visible without this entry: built-in, shared or own.
     * Keeping a template the entry already had is always allowed (the author may have unshared it since).
     */
    private boolean canUseTemplate(final UUID entryId, final UUID templateId) {
        List<UUID> current = jdbc.queryForList("select TEMPLATE_ID from ENTRY where ID = ?", UUID.class, entryId);
        if (!current.isEmpty() && templateId.equals(current.get(0))) {
            return true;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select OWNER_ID, BUILT_IN, SHARED from PRACTICE_TEMPLATE where ID = ?", templateId);
        if (rows.isEmpty()) {
            return false;
        }
        Map<String, Object> t = rows.get(0);
        return Boolean.TRUE.equals(t.get("BUILT_IN")) || Boolean.TRUE.equals(t.get("SHARED"))
                || currentUserId().equals(t.get("OWNER_ID"));
    }

    public boolean canWrite(final Block block) {
        UUID me = currentUserId();
        if (!entityStates.isNew(block)) {
            List<UUID> stored = jdbc.queryForList(
                    "select e.OWNER_ID from BLOCK b join ENTRY e on e.ID = b.ENTRY_ID where b.ID = ?",
                    UUID.class, block.getId());
            if (!stored.isEmpty() && !stored.get(0).equals(me)) {
                return false;
            }
        }
        Entry entry = block.getEntry();
        if (entry == null) {
            return block.getColumn() == null;
        }
        if (block.getColumn() != null && !columnBelongsToEntryTemplate(block.getColumn().getId(), entry)) {
            return false;
        }
        UUID entryOwner = storedEntryOwner(entry.getId());
        return entryOwner == null ? canWrite(entry) : entryOwner.equals(me);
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

    public boolean canWrite(final MoodCheckIn checkIn) {
        UUID me = currentUserId();
        if (!entityStates.isNew(checkIn)) {
            List<UUID> stored = jdbc.queryForList("select OWNER_ID from MOOD_CHECK_IN where ID = ?", UUID.class,
                    checkIn.getId());
            if (!stored.isEmpty() && !stored.get(0).equals(me)) {
                return false;
            }
        }
        if (checkIn.getOwner() != null && !Objects.equals(checkIn.getOwner().getId(), me)) {
            return false;
        }
        if (entityStates.isLoaded(checkIn, "entry") && checkIn.getEntry() != null) {
            UUID entryOwner = storedEntryOwner(checkIn.getEntry().getId());
            if (entryOwner == null ? !canWrite(checkIn.getEntry()) : !entryOwner.equals(me)) {
                return false;
            }
        }
        if (entityStates.isLoaded(checkIn, "tags") && checkIn.getTags() != null) {
            for (EmotionTag tag : checkIn.getTags()) {
                if (!canUseTag(tag, me)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A tag may be attached if it is built-in or mine; a tag not saved yet must be mine. */
    private boolean canUseTag(final EmotionTag tag, final UUID me) {
        List<Map<String, Object>> rows = jdbc.queryForList("select OWNER_ID from EMOTION_TAG where ID = ?",
                tag.getId());
        if (rows.isEmpty()) {
            return tag.getOwner() == null ? tag.getCode() == null : me.equals(tag.getOwner().getId());
        }
        Object owner = rows.get(0).get("OWNER_ID");
        return owner == null || me.equals(owner);
    }

    /** Only own tags can be written; built-in ones belong to nobody. */
    public boolean canWrite(final EmotionTag tag) {
        UUID me = currentUserId();
        if (!entityStates.isNew(tag)) {
            List<Map<String, Object>> rows = jdbc.queryForList("select OWNER_ID from EMOTION_TAG where ID = ?",
                    tag.getId());
            if (!rows.isEmpty() && !me.equals(rows.get(0).get("OWNER_ID"))) {
                return false;
            }
        }
        if (tag.getCode() != null) {
            return false;
        }
        return tag.getOwner() == null || Objects.equals(tag.getOwner().getId(), me);
    }

    /** A cell's column must come from the template of its own entry. */
    private boolean columnBelongsToEntryTemplate(final UUID columnId, final Entry entry) {
        List<UUID> columnTemplate = jdbc.queryForList(
                "select TEMPLATE_ID from PRACTICE_COLUMN where ID = ?", UUID.class, columnId);
        if (columnTemplate.isEmpty()) {
            return false;
        }
        List<UUID> stored = jdbc.queryForList("select TEMPLATE_ID from ENTRY where ID = ?", UUID.class,
                entry.getId());
        UUID entryTemplate = !stored.isEmpty() && stored.get(0) != null ? stored.get(0)
                : entry.getTemplate() == null ? null : entry.getTemplate().getId();
        return columnTemplate.get(0).equals(entryTemplate);
    }

    private UUID storedEntryOwner(final UUID entryId) {
        List<UUID> owners = jdbc.queryForList("select OWNER_ID from ENTRY where ID = ?", UUID.class, entryId);
        return owners.isEmpty() ? null : owners.get(0);
    }

    private UUID currentUserId() {
        return ((User) currentAuthentication.getUser()).getId();
    }
}
