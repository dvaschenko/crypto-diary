package com.company.diary.doc;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Anything personal in the diary. Serialized to JSON (with {@code type}) and sealed as one document.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = EntryDoc.class, name = "ENTRY"),
        @JsonSubTypes.Type(value = MoodDoc.class, name = "MOOD"),
        @JsonSubTypes.Type(value = TemplateDoc.class, name = "TEMPLATE"),
        @JsonSubTypes.Type(value = TagDoc.class, name = "TAG")
})
public abstract sealed class DiaryDoc permits EntryDoc, MoodDoc, TemplateDoc, TagDoc {

    /** Format version of the JSON inside, for future migrations. */
    private int schema = 1;
    private UUID id;
    private boolean trashed;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public int getSchema() {
        return schema;
    }

    public void setSchema(final int schema) {
        this.schema = schema;
    }

    public UUID getId() {
        return id;
    }

    public void setId(final UUID id) {
        this.id = id;
    }

    public boolean isTrashed() {
        return trashed;
    }

    public void setTrashed(final boolean trashed) {
        this.trashed = trashed;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(final OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(final OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
