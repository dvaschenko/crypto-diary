package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.PracticeColumn;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * A practice as a table: one line per row index, one cell editor per column,
 * and a lock button for the whole row.
 */
public class PracticeGrid extends VerticalLayout {

    public PracticeGrid(final List<PracticeColumn> columns, final int rows,
                        final Map<String, Block> cells,
                        final Function<PracticeColumn, String> title,
                        final Function<PracticeColumn, String> hint,
                        final Function<Block, BlockEditor> editorFactory,
                        final IntConsumer lockRow,
                        final IntPredicate rowLocked) {
        setPadding(false);
        setSpacing(false);
        setWidthFull();

        HorizontalLayout header = new HorizontalLayout();
        header.setWidthFull();
        for (PracticeColumn column : columns) {
            Span span = new Span(title.apply(column));
            span.getStyle().set("font-weight", "600");
            header.add(span);
            header.setFlexGrow(1, span);
        }
        add(header);

        for (int row = 0; row < rows; row++) {
            HorizontalLayout line = new HorizontalLayout();
            line.setWidthFull();
            line.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.START);
            for (PracticeColumn column : columns) {
                BlockEditor editor = editorFactory.apply(cells.get(key(row, column)));
                editor.setPlaceholder(hint.apply(column));
                line.add(editor);
                line.setFlexGrow(1, editor);
            }
            int r = row;
            Button lock = new Button(rowLocked.test(row) ? VaadinIcon.LOCK.create() : VaadinIcon.UNLOCK.create(),
                    e -> lockRow.accept(r));
            lock.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            lock.setId("row-" + row + "-lock");
            line.add(lock);
            add(line);
        }
    }

    public static String key(final int row, final PracticeColumn column) {
        return row + ":" + column.getId();
    }
}
