package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.entity.User;
import io.jmix.core.EntityStates;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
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
        return entry.getOwner() == null || Objects.equals(entry.getOwner().getId(), me);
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
            return true;
        }
        UUID entryOwner = storedEntryOwner(entry.getId());
        return entryOwner == null ? canWrite(entry) : entryOwner.equals(me);
    }

    private UUID storedEntryOwner(final UUID entryId) {
        List<UUID> owners = jdbc.queryForList("select OWNER_ID from ENTRY where ID = ?", UUID.class, entryId);
        return owners.isEmpty() ? null : owners.get(0);
    }

    private UUID currentUserId() {
        return ((User) currentAuthentication.getUser()).getId();
    }
}
