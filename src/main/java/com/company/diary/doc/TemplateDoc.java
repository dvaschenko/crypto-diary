package com.company.diary.doc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A private practice template; {@code sharedCopyId} points to its open published copy, if shared.
 */
public final class TemplateDoc extends DiaryDoc {

    private String name;
    private String description;
    private Integer rowCount;
    private List<ColumnDoc> columns = new ArrayList<>();
    private UUID sharedCopyId;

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

    public Integer getRowCount() {
        return rowCount;
    }

    public void setRowCount(final Integer rowCount) {
        this.rowCount = rowCount;
    }

    public List<ColumnDoc> getColumns() {
        return columns;
    }

    public void setColumns(final List<ColumnDoc> columns) {
        this.columns = columns;
    }

    public UUID getSharedCopyId() {
        return sharedCopyId;
    }

    public void setSharedCopyId(final UUID sharedCopyId) {
        this.sharedCopyId = sharedCopyId;
    }
}
