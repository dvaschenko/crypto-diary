package com.company.diary.view.practice;

import com.company.diary.doc.ColumnDoc;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.practice.PracticeTemplateInvalidException;
import com.company.diary.practice.TemplateService;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.common.HiddenDiaryPanel;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.util.UUID;

/**
 * Edits a private practice template: name, description, rows, columns. Removing a column archives it.
 */
@Route(value = "templates/:id", layout = MainView.class)
@ViewController(id = "TemplateEditor")
@ViewDescriptor(path = "template-editor-view.xml")
public class TemplateEditorView extends StandardView {

    @ViewComponent
    private VerticalLayout content;

    @Autowired
    private DiaryCache cache;
    @Autowired
    private TemplateService templateService;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private ObjectProvider<HiddenDiaryPanel> hiddenPanels;
    @Autowired
    private Messages messages;
    @Autowired
    private Notifications notifications;

    private String idParam;
    private TemplateDoc doc;

    @Override
    public void beforeEnter(final BeforeEnterEvent event) {
        idParam = event.getRouteParameters().get("id").orElse("new");
        super.beforeEnter(event);
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        start();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        if (event.isErased()) {
            doc = null;
            getUI().ifPresent(ui -> ui.navigate("practices"));
        } else if (event.isLocked()) {
            doc = null;
            content.removeAll();
            content.add(hiddenPanels.getObject().create(this::start));
        } else if (doc == null) {
            start();
        }
    }

    TemplateDoc document() {
        return doc;
    }

    private void start() {
        content.removeAll();
        if (!vaultService.isUnlocked()) {
            content.add(hiddenPanels.getObject().create(this::start));
            return;
        }
        if ("new".equals(idParam)) {
            doc = new TemplateDoc();
            ColumnDoc first = new ColumnDoc();
            first.setId(UUID.randomUUID());
            doc.getColumns().add(first);
        } else {
            try {
                doc = cache.find(UUID.fromString(idParam), TemplateDoc.class).orElse(null);
            } catch (IllegalArgumentException e) {
                doc = null;
            }
            if (doc == null) {
                getUI().ifPresent(ui -> ui.navigate("practices"));
                return;
            }
        }
        render();
    }

    private void render() {
        content.removeAll();
        TextField name = new TextField(message("name"));
        name.setId("nameField");
        name.setWidth("28em");
        name.setValue(doc.getName() == null ? "" : doc.getName());
        name.addValueChangeListener(e -> doc.setName(e.getValue()));
        TextArea description = new TextArea(message("description"));
        description.setId("descriptionField");
        description.setWidth("28em");
        description.setValue(doc.getDescription() == null ? "" : doc.getDescription());
        description.addValueChangeListener(e -> doc.setDescription(e.getValue()));
        Checkbox fixed = new Checkbox(message("fixedRows"));
        fixed.setId("fixedRowsField");
        IntegerField rows = new IntegerField(message("rowCount"));
        rows.setId("rowCountField");
        rows.setMin(1);
        rows.setMax(PracticeTemplate.MAX_ROWS);
        fixed.setValue(doc.getRowCount() != null);
        rows.setValue(doc.getRowCount());
        rows.setEnabled(fixed.getValue());
        fixed.addValueChangeListener(e -> {
            rows.setEnabled(e.getValue());
            doc.setRowCount(e.getValue() ? (rows.getValue() == null ? 10 : rows.getValue()) : null);
            rows.setValue(doc.getRowCount());
        });
        rows.addValueChangeListener(e -> {
            if (fixed.getValue()) {
                doc.setRowCount(e.getValue());
            }
        });
        if (doc.getSharedCopyId() != null) {
            content.add(new H4(message("sharedNote")));
        }
        content.add(name, description, new HorizontalLayout(fixed, rows), new H4(message("columns")));
        VerticalLayout columns = new VerticalLayout();
        columns.setPadding(false);
        renderColumns(columns);
        content.add(columns);
        Button save = new Button(message("save"), e -> save());
        save.setId("saveTemplateButton");
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button(message("cancel"), e -> getUI().ifPresent(ui -> ui.navigate("practices")));
        content.add(new HorizontalLayout(save, cancel));
    }

    private void renderColumns(final VerticalLayout columns) {
        columns.removeAll();
        int i = 0;
        for (ColumnDoc column : doc.getColumns()) {
            if (column.isArchived()) {
                continue;
            }
            final int index = i++;
            TextField title = new TextField();
            title.setId("column-" + index + "-title");
            title.setPlaceholder(message("column.title"));
            title.setValue(column.getTitle() == null ? "" : column.getTitle());
            title.addValueChangeListener(e -> column.setTitle(e.getValue()));
            TextField hint = new TextField();
            hint.setId("column-" + index + "-hint");
            hint.setPlaceholder(message("column.hint"));
            hint.setValue(column.getHint() == null ? "" : column.getHint());
            hint.addValueChangeListener(e -> column.setHint(e.getValue()));
            Button remove = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> {
                column.setArchived(true);
                renderColumns(columns);
            });
            remove.setId("column-" + index + "-remove");
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            columns.add(new HorizontalLayout(title, hint, remove));
        }
        Button add = new Button(message("addColumn"), VaadinIcon.PLUS.create(), e -> {
            ColumnDoc c = new ColumnDoc();
            c.setId(UUID.randomUUID());
            doc.getColumns().add(c);
            renderColumns(columns);
        });
        add.setId("addColumnButton");
        add.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        columns.add(add);
    }

    private void save() {
        doc.getColumns().removeIf(c -> !c.isArchived() && (c.getTitle() == null || c.getTitle().isBlank())
                && (c.getHint() == null || c.getHint().isBlank()));
        try {
            templateService.save(doc);
            notifications.create(message("saved")).show();
            getUI().ifPresent(ui -> ui.navigate("practices"));
        } catch (com.company.diary.doc.DocumentConflictException e) {
            notifications.create(message("conflict")).withType(Notifications.Type.WARNING).show();
        } catch (PracticeTemplateInvalidException e) {
            notifications.create(messages.getMessage("com.company.diary.practice", e.getMessageKey()))
                    .withType(Notifications.Type.WARNING).show();
            render();
        }
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }
}
