package com.company.diary.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * A column of a practice template. Columns are archived, never deleted, so old answers keep their column.
 */
@JmixEntity
@Table(name = "PRACTICE_COLUMN", indexes = {
        @Index(name = "IDX_PRACTICE_COLUMN_TEMPLATE", columnList = "TEMPLATE_ID")
})
@Entity
public class PracticeColumn {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @NotNull
    @JoinColumn(name = "TEMPLATE_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PracticeTemplate template;

    @NotNull
    @Column(name = "POSITION_", nullable = false)
    private Integer position;

    @Column(name = "CODE", length = 64)
    private String code;

    @InstanceName
    @Column(name = "TITLE")
    private String title;

    @Column(name = "HINT")
    private String hint;

    @Column(name = "ARCHIVED", nullable = false)
    private Boolean archived = false;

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

    public PracticeTemplate getTemplate() {
        return template;
    }

    public void setTemplate(final PracticeTemplate template) {
        this.template = template;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(final Integer position) {
        this.position = position;
    }

    public String getCode() {
        return code;
    }

    public void setCode(final String code) {
        this.code = code;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(final String title) {
        this.title = title;
    }

    public String getHint() {
        return hint;
    }

    public void setHint(final String hint) {
        this.hint = hint;
    }

    public Boolean getArchived() {
        return archived;
    }

    public void setArchived(final Boolean archived) {
        this.archived = archived;
    }
}
