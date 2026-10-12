package com.company.diary.view.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Route;
import io.jmix.core.EntityStates;
import io.jmix.core.Messages;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Comparator;
import java.util.List;

/**
 * Editor of a user's practice template. Saved columns are archived instead of deleted,
 * so practices already filled in keep their answers.
 */
@Route(value = "practices/:id", layout = MainView.class)
@ViewController(id = "PracticeTemplate.detail")
@ViewDescriptor(path = "practice-template-detail-view.xml")
@EditedEntityContainer("templateDc")
public class PracticeTemplateDetailView extends StandardDetailView<PracticeTemplate> {

    private static final String PRACTICE_MESSAGES = "com.company.diary.practice";

    @ViewComponent
    private VerticalLayout columnsBox;
    @ViewComponent
    private CollectionContainer<PracticeColumn> columnsDc;
    @ViewComponent
    private DataContext dataContext;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private Messages messages;
    @Autowired
    private Notifications notifications;
    @Autowired
    private EntityStates entityStates;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        if (activeColumns().isEmpty()) {
            addColumn();
        } else {
            rebuild();
        }
    }

    @Subscribe(id = "addColumnButton", subject = "clickListener")
    public void onAddColumnButtonClick(final ClickEvent<JmixButton> event) {
        addColumn();
    }

    private void addColumn() {
        PracticeColumn column = dataContext.create(PracticeColumn.class);
        column.setTemplate(getEditedEntity());
        column.setPosition(columnsDc.getItems().stream().mapToInt(PracticeColumn::getPosition).max().orElse(-1) + 1);
        columnsDc.getMutableItems().add(column);
        rebuild();
    }

    private List<PracticeColumn> activeColumns() {
        return columnsDc.getItems().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getArchived()))
                .sorted(Comparator.comparing(PracticeColumn::getPosition))
                .toList();
    }

    private void rebuild() {
        columnsBox.removeAll();
        List<PracticeColumn> active = activeColumns();
        for (int i = 0; i < active.size(); i++) {
            PracticeColumn column = active.get(i);
            columnsBox.add(new ColumnEditor(column, i, messageBundle.getMessage("column.title"),
                    messageBundle.getMessage("column.hint"), () -> {
                        archive(column);
                        rebuild();
                    }));
        }
    }

    /** New columns are dropped; saved ones are archived so filled-in practices keep their answers. */
    private void archive(final PracticeColumn column) {
        if (entityStates.isNew(column)) {
            columnsDc.getMutableItems().remove(column);
            dataContext.remove(column);
        } else {
            column.setArchived(true);
        }
    }

    /**
     * The server-side rules (name, at least one column, rows) checked here first, so the view stays open.
     * A column left without a title is not a column.
     */
    @Subscribe
    public void onBeforeSave(final BeforeSaveEvent event) {
        activeColumns().stream()
                .filter(c -> c.getTitle() == null || c.getTitle().isBlank())
                .forEach(this::archive);
        PracticeTemplate template = getEditedEntity();
        String error = null;
        if (template.getName() == null || template.getName().isBlank()) {
            error = "template.noName";
        } else if (template.getRowCount() != null
                && (template.getRowCount() <= 0 || template.getRowCount() > PracticeTemplate.MAX_ROWS)) {
            error = "template.badRows";
        } else if (activeColumns().isEmpty()) {
            error = "template.noColumns";
        }
        if (error != null) {
            event.preventSave();
            rebuild();
            notifications.create(messages.getMessage(PRACTICE_MESSAGES, error))
                    .withType(Notifications.Type.WARNING)
                    .show();
        }
    }
}
