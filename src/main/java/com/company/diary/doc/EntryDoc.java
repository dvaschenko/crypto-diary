package com.company.diary.doc;

import com.company.diary.entity.EntryKind;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * A free entry (blocks) or a filled practice (rows of cells by the copied columns).
 */
public final class EntryDoc extends DiaryDoc {

    private LocalDate date;
    private String title;
    private EntryKind kind = EntryKind.FREE;
    private TemplateRef template;
    private Integer rowCount;
    private List<ColumnCopy> columns = new ArrayList<>();
    private List<BlockDoc> blocks = new ArrayList<>();
    private List<List<String>> rows = new ArrayList<>();

    public LocalDate getDate() {
        return date;
    }

    public void setDate(final LocalDate date) {
        this.date = date;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(final String title) {
        this.title = title;
    }

    public EntryKind getKind() {
        return kind;
    }

    public void setKind(final EntryKind kind) {
        this.kind = kind;
    }

    public TemplateRef getTemplate() {
        return template;
    }

    public void setTemplate(final TemplateRef template) {
        this.template = template;
    }

    public Integer getRowCount() {
        return rowCount;
    }

    public void setRowCount(final Integer rowCount) {
        this.rowCount = rowCount;
    }

    public List<ColumnCopy> getColumns() {
        return columns;
    }

    public void setColumns(final List<ColumnCopy> columns) {
        this.columns = columns;
    }

    public List<BlockDoc> getBlocks() {
        return blocks;
    }

    public void setBlocks(final List<BlockDoc> blocks) {
        this.blocks = blocks;
    }

    public List<List<String>> getRows() {
        return rows;
    }

    public void setRows(final List<List<String>> rows) {
        this.rows = rows;
    }
}
