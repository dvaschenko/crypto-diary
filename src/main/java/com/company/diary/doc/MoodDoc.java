package com.company.diary.doc;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A mood check-in. Tags are built-in codes or {@code own:<uuid>} of own tags.
 */
public final class MoodDoc extends DiaryDoc {

    private OffsetDateTime at;
    private int score;
    private List<String> tags = new ArrayList<>();
    private String note;
    private UUID entryId;

    public OffsetDateTime getAt() {
        return at;
    }

    public void setAt(final OffsetDateTime at) {
        this.at = at;
    }

    public int getScore() {
        return score;
    }

    public void setScore(final int score) {
        this.score = score;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(final List<String> tags) {
        this.tags = tags;
    }

    public String getNote() {
        return note;
    }

    public void setNote(final String note) {
        this.note = note;
    }

    public UUID getEntryId() {
        return entryId;
    }

    public void setEntryId(final UUID entryId) {
        this.entryId = entryId;
    }
}
