package com.company.diary.entity;

import io.jmix.core.entity.annotation.EmbeddedParameters;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.CreatedDate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A mood check-in. Score and tags are stored in clear (charts count them); only the note can be locked.
 */
@JmixEntity
@Table(name = "MOOD_CHECK_IN", indexes = {
        @Index(name = "IDX_MOOD_CHECK_IN_OWNER_AT", columnList = "OWNER_ID, CHECKED_AT"),
        @Index(name = "IDX_MOOD_CHECK_IN_ENTRY", columnList = "ENTRY_ID")
})
@Entity
public class MoodCheckIn {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @NotNull
    @JoinColumn(name = "OWNER_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User owner;

    @NotNull
    @Column(name = "CHECKED_AT", nullable = false)
    private OffsetDateTime at;

    @NotNull
    @Column(name = "SCORE", nullable = false)
    private Integer score;

    @EmbeddedParameters(nullAllowed = false)
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "locked", column = @Column(name = "NOTE_LOCKED")),
            @AttributeOverride(name = "plain", column = @Column(name = "NOTE_PLAIN")),
            @AttributeOverride(name = "cipher", column = @Column(name = "NOTE_CIPHER")),
            @AttributeOverride(name = "nonce", column = @Column(name = "NOTE_NONCE")),
            @AttributeOverride(name = "lost", column = @Column(name = "NOTE_LOST"))
    })
    private SecretText note;

    @JoinColumn(name = "ENTRY_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private Entry entry;

    @JoinTable(name = "MOOD_CHECK_IN_TAG",
            joinColumns = @JoinColumn(name = "CHECK_IN_ID", referencedColumnName = "ID"),
            inverseJoinColumns = @JoinColumn(name = "TAG_ID", referencedColumnName = "ID"))
    @ManyToMany
    private List<EmotionTag> tags;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private OffsetDateTime createdDate;

    public UUID getId() {
        return id;
    }

    public void setId(final UUID id) {
        this.id = id;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(final Integer version) {
        this.version = version;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(final User owner) {
        this.owner = owner;
    }

    public OffsetDateTime getAt() {
        return at;
    }

    public void setAt(final OffsetDateTime at) {
        this.at = at;
    }

    public Integer getScore() {
        return score;
    }

    public void setScore(final Integer score) {
        this.score = score;
    }

    public SecretText getNote() {
        return note;
    }

    public void setNote(final SecretText note) {
        this.note = note;
    }

    public Entry getEntry() {
        return entry;
    }

    public void setEntry(final Entry entry) {
        this.entry = entry;
    }

    public List<EmotionTag> getTags() {
        return tags;
    }

    public void setTags(final List<EmotionTag> tags) {
        this.tags = tags;
    }

    public OffsetDateTime getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(final OffsetDateTime createdDate) {
        this.createdDate = createdDate;
    }
}
