package com.company.diary.doc;

/**
 * A practice column as it was when the practice was started.
 */
public class ColumnCopy {

    private String title;
    private String hint;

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

    public static ColumnCopy of(final String title, final String hint) {
        ColumnCopy column = new ColumnCopy();
        column.setTitle(title);
        column.setHint(hint);
        return column;
    }
}
