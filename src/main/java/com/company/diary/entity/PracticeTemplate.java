package com.company.diary.entity;

import io.jmix.core.DeletePolicy;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.OnDelete;
import io.jmix.core.metamodel.annotation.Composition;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A practice template: built-in (owner is null, texts come from messages by code) or user-made.
 */
@JmixEntity
@Table(name = "PRACTICE_TEMPLATE", indexes = {
        @Index(name = "IDX_PRACTICE_TEMPLATE_OWNER", columnList = "OWNER_ID")
})
@Entity
public class PracticeTemplate {

    /** Upper bound for a fixed row count: a typo like 3000 would create thousands of cells. */
    public static final int MAX_ROWS = 200;

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @JoinColumn(name = "OWNER_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private User owner;

    @Column(name = "BUILT_IN", nullable = false)
    private Boolean builtIn = false;

    @Column(name = "CODE", length = 64)
    private String code;

    @InstanceName
    @Column(name = "NAME")
    private String name;

    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    @Column(name = "SHARED", nullable = false)
    private Boolean shared = false;

    @Column(name = "ROW_COUNT")
    private Integer rowCount;

    @Column(name = "ARCHIVED", nullable = false)
    private Boolean archived = false;

    @OnDelete(DeletePolicy.CASCADE)
    @Composition
    @OrderBy("position")
    @OneToMany(mappedBy = "template")
    private List<PracticeColumn> columns;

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

    public Boolean getBuiltIn() {
        return builtIn;
    }

    public void setBuiltIn(final Boolean builtIn) {
        this.builtIn = builtIn;
    }

    public String getCode() {
        return code;
    }

    public void setCode(final String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(final String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(final String description) {
        this.description = description;
    }

    public Boolean getShared() {
        return shared;
    }

    public void setShared(final Boolean shared) {
        this.shared = shared;
    }

    public Integer getRowCount() {
        return rowCount;
    }

    public void setRowCount(final Integer rowCount) {
        this.rowCount = rowCount;
    }

    public Boolean getArchived() {
        return archived;
    }

    public void setArchived(final Boolean archived) {
        this.archived = archived;
    }

    public List<PracticeColumn> getColumns() {
        return columns;
    }

    public void setColumns(final List<PracticeColumn> columns) {
        this.columns = columns;
    }

    public OffsetDateTime getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(final OffsetDateTime createdDate) {
        this.createdDate = createdDate;
    }
}
