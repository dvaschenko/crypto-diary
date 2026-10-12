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

    public ColumnEditor(final PracticeColumn column, final int index, final String titleLabel,
                        final String hintLabel, final Runnable onArchive) {
        TextField title = new TextField(titleLabel);
        title.setId("column-" + index + "-title");
        title.setValue(column.getTitle() == null ? "" : column.getTitle());
        title.addValueChangeListener(e -> column.setTitle(e.getValue()));
        TextField hint = new TextField(hintLabel);
        hint.setId("column-" + index + "-hint");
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
