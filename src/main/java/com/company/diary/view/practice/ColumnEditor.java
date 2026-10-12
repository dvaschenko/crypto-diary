package com.company.diary.view.practice;

import com.company.diary.entity.PracticeColumn;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;

/**
 * One column of a template in the editor: title, hint, remove.
 */
public class ColumnEditor extends HorizontalLayout {

    /** PRACTICE_COLUMN.TITLE and HINT are VARCHAR(255). */
    private static final int MAX_LENGTH = 255;

    public ColumnEditor(final PracticeColumn column, final int index, final String titleLabel,
                        final String hintLabel, final Runnable onArchive) {
        TextField title = new TextField(titleLabel);
        title.setId("column-" + index + "-title");
        title.setMaxLength(MAX_LENGTH);
        title.setValue(column.getTitle() == null ? "" : column.getTitle());
        title.addValueChangeListener(e -> column.setTitle(e.getValue()));
        TextField hint = new TextField(hintLabel);
        hint.setId("column-" + index + "-hint");
        hint.setMaxLength(MAX_LENGTH);
        hint.setValue(column.getHint() == null ? "" : column.getHint());
        hint.addValueChangeListener(e -> column.setHint(e.getValue()));
        Button archive = new Button(VaadinIcon.TRASH.create(), e -> onArchive.run());
        archive.setId("column-" + index + "-archive");
        archive.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        setWidthFull();
        setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        add(title, hint, archive);
        setFlexGrow(1, title, hint);
    }
}
