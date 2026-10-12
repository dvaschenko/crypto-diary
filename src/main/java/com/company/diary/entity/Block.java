package com.company.diary.entity;

import io.jmix.core.entity.annotation.EmbeddedParameters;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@JmixEntity
@Table(name = "BLOCK", indexes = {
        @Index(name = "IDX_BLOCK_ENTRY", columnList = "ENTRY_ID")
})
@Entity
public class Block {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @NotNull
    @JoinColumn(name = "ENTRY_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Entry entry;

    @NotNull
    @Column(name = "POSITION_", nullable = false)
    private Integer position;

    @NotNull
    @Column(name = "TYPE_", nullable = false)
    private String type = BlockType.PARAGRAPH.getId();

    @Column(name = "ROW_INDEX")
    private Integer rowIndex;

    @JoinColumn(name = "COLUMN_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private PracticeColumn column;

    @EmbeddedParameters(nullAllowed = false)
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "locked", column = @Column(name = "CONTENT_LOCKED")),
            @AttributeOverride(name = "plain", column = @Column(name = "CONTENT_PLAIN")),
            @AttributeOverride(name = "cipher", column = @Column(name = "CONTENT_CIPHER")),
            @AttributeOverride(name = "nonce", column = @Column(name = "CONTENT_NONCE")),
            @AttributeOverride(name = "lost", column = @Column(name = "CONTENT_LOST"))
    })
    private SecretText content;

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

    public Entry getEntry() {
        return entry;
    }

    public void setEntry(final Entry entry) {
        this.entry = entry;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(final Integer position) {
        this.position = position;
    }

    public BlockType getType() {
        return type == null ? null : BlockType.fromId(type);
    }

    public void setType(final BlockType type) {
        this.type = type == null ? null : type.getId();
    }

    public Integer getRowIndex() {
        return rowIndex;
    }

    public void setRowIndex(final Integer rowIndex) {
        this.rowIndex = rowIndex;
    }

    public PracticeColumn getColumn() {
        return column;
    }

    public void setColumn(final PracticeColumn column) {
        this.column = column;
    }

    public SecretText getContent() {
        return content;
    }

    public void setContent(final SecretText content) {
        this.content = content;
    }
}
