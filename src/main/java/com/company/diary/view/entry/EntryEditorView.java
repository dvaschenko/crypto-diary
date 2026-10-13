package com.company.diary.view.entry;

import com.company.diary.doc.BlockDoc;
import com.company.diary.doc.ColumnCopy;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entry.EntryService;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.common.HiddenDiaryPanel;
import com.company.diary.view.main.MainView;
import com.company.diary.view.mood.MoodDialogs;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.Route;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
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

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Writes an entry or a practice. Saves itself 3 seconds after typing stops. While the diary is hidden it
 * writes blind: only a document created in this window can be edited, and it disappears once left.
 */
@Route(value = "entries/:id", layout = MainView.class)
@ViewController(id = "EntryEditor")
@ViewDescriptor(path = "entry-editor-view.xml")
public class EntryEditorView extends StandardView {

    static final int AUTOSAVE_MS = 3000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    @ViewComponent
    private VerticalLayout content;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private DiaryCache cache;
    @Autowired
    private EntryService entryService;
    @Autowired
    private DataManager dataManager;
    @Autowired
    private ObjectProvider<HiddenDiaryPanel> hiddenPanels;
    @Autowired
    private Messages messages;
    @Autowired
    private Notifications notifications;
    @Autowired
    private MoodDialogs moodDialogs;

    private String idParam;
    private String templateParam;
    private EntryDoc doc;
    /** The document was created here while the diary was hidden: it may be written, not read back. */
    private boolean blind;
    private final Span status = new Span();

    @Override
    public void beforeEnter(final BeforeEnterEvent event) {
        idParam = event.getRouteParameters().get("id").orElse("new");
        templateParam = event.getLocation().getQueryParameters().getSingleParameter("template").orElse(null);
        super.beforeEnter(event);
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        start();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        if (event.isErased()) {
            // erased (or panic): whatever this screen holds belongs to a diary that no longer exists
            doc = null;
            blind = false;
            getUI().ifPresent(ui -> ui.navigate("entries"));
        } else if (event.isLocked()) {
            if (blind && doc != null) {
                save(); // written blind: keep it, but stop showing it; after "Open" it is readable here
                if (doc != null && doc.getId() != null) {
                    idParam = doc.getId().toString();
                }
            }
            doc = null; // drop the decrypted copy; the cache is gone too
            blind = false;
            showHidden();
        } else if (doc == null) {
            start();
        }
    }

    /** The document being written, for tests. */
    EntryDoc document() {
        return doc;
    }

    private void start() {
        boolean isNew = "new".equals(idParam);
        if (!isNew && !vaultService.isUnlocked()) {
            showHidden();
            return;
        }
        if (isNew) {
            if (!vaultService.hasVault()) {
                return; // the welcome wizard takes over
            }
            blind = !vaultService.isUnlocked();
            Optional<EntryDoc> created = templateParam == null ? Optional.of(entryService.newEntry())
                    : newPractice(templateParam);
            if (created.isEmpty()) {
                notifications.create(message("templateMissing")).withType(Notifications.Type.WARNING).show();
                getUI().ifPresent(ui -> ui.navigate("entries"));
                return;
            }
            doc = created.get();
        } else {
            Optional<EntryDoc> found = parse(idParam).flatMap(id -> cache.find(id, EntryDoc.class));
            if (found.isEmpty() || found.get().isTrashed()) {
                notifications.create(message("notFound")).withType(Notifications.Type.WARNING).show();
                getUI().ifPresent(ui -> ui.navigate("entries"));
                return;
            }
            doc = found.get();
        }
        render();
    }

    private Optional<EntryDoc> newPractice(final String template) {
        Optional<UUID> id = parse(template);
        if (id.isEmpty()) {
            return Optional.empty();
        }
        if (vaultService.isUnlocked()) {
            Optional<TemplateDoc> own = cache.find(id.get(), TemplateDoc.class);
            if (own.isPresent()) {
                return Optional.of(entryService.newPractice(own.get()));
            }
        }
        return dataManager.load(PracticeTemplate.class).id(id.get())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                .optional()
                .map(entryService::newPractice);
    }

    private void showHidden() {
        content.removeAll();
        content.add(hiddenPanels.getObject().create(this::start));
    }

    private void render() {
        content.removeAll();
        Button back = new Button(message("back"), VaadinIcon.ARROW_LEFT.create(),
                e -> getUI().ifPresent(ui -> ui.navigate("entries")));
        back.setId("backButton");
        back.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        TextField title = new TextField();
        title.setId("titleField");
        title.setPlaceholder(doc.getKind() == EntryKind.PRACTICE && doc.getTemplate() != null
                ? doc.getTemplate().getName() : message("title"));
        title.setValue(doc.getTitle() == null ? "" : doc.getTitle());
        title.setValueChangeMode(ValueChangeMode.LAZY);
        title.setValueChangeTimeout(AUTOSAVE_MS);
        title.setWidth("24em");
        diaryText(title);
        title.addValueChangeListener(e -> {
            doc.setTitle(e.getValue());
            save();
        });
        DatePicker date = new DatePicker(doc.getDate());
        date.setId("dateField");
        date.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                doc.setDate(e.getValue());
                save();
            }
        });
        Button trash = new Button(VaadinIcon.TRASH.create(), e -> {
            if (doc.getId() != null) {
                doc.setTrashed(true);
                cache.save(doc);
            }
            getUI().ifPresent(ui -> ui.navigate("entries"));
        });
        trash.setId("trashButton");
        trash.setTooltipText(message("toTrash"));
        trash.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        Button mood = new Button(message("moodButton"), VaadinIcon.SMILEY_O.create(), e -> {
            cache.save(doc); // the check-in links to a saved entry
            moodDialogs.open(doc.getId(), () -> notifications.create(message("moodSaved")).show());
        });
        mood.setId("moodButton");
        mood.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        status.setId("saveStatus");
        HorizontalLayout header = new HorizontalLayout(back, title, date, mood, trash, status);
        header.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        header.setWrap(true);
        content.add(header);
        if (blind) {
            Paragraph note = new Paragraph(message("blindNote"));
            note.setId("blindNote");
            note.addClassName("diary-warning");
            content.add(note);
        }
        VerticalLayout body = new VerticalLayout();
        body.setId("editorBody");
        body.addClassName("diary-editor");
        body.setPadding(false);
        content.add(body);
        if (doc.getKind() == EntryKind.PRACTICE) {
            renderPractice(body);
        } else {
            renderBlocks(body);
        }
    }

    private void renderBlocks(final VerticalLayout body) {
        body.removeAll();
        List<BlockDoc> blocks = doc.getBlocks();
        for (int i = 0; i < blocks.size(); i++) {
            body.add(blockRow(body, i));
        }
        Button add = new Button(message("addBlock"), VaadinIcon.PLUS.create(), e -> {
            addBlock(body, blocks.size());
        });
        add.setId("addBlockButton");
        add.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        body.add(add);
    }

    private HorizontalLayout blockRow(final VerticalLayout body, final int index) {
        BlockDoc block = doc.getBlocks().get(index);
        TextArea text = new TextArea();
        text.setId("block-" + index + "-text");
        text.setWidthFull();
        text.setValue(block.getText() == null ? "" : block.getText());
        text.setValueChangeMode(ValueChangeMode.LAZY);
        text.setValueChangeTimeout(AUTOSAVE_MS);
        text.addClassName("diary-block");
        if (block.getType() == BlockType.LIST_ITEM) {
            text.addClassName("diary-list-item");
        }
        diaryText(text);
        text.addValueChangeListener(e -> {
            block.setText(e.getValue());
            save();
        });
        text.addKeyDownListener(Key.ENTER, e -> addBlock(body, index + 1), KeyModifier.CONTROL);
        Button kind = new Button(block.getType() == BlockType.LIST_ITEM ? VaadinIcon.LIST_UL.create()
                : VaadinIcon.PARAGRAPH.create(), e -> {
            block.setType(block.getType() == BlockType.LIST_ITEM ? BlockType.PARAGRAPH : BlockType.LIST_ITEM);
            save();
            renderBlocks(body);
        });
        kind.setId("block-" + index + "-kind");
        kind.setTooltipText(message("toggleList"));
        Button up = new Button(VaadinIcon.ARROW_UP.create(), e -> move(body, index, -1));
        up.setId("block-" + index + "-up");
        Button down = new Button(VaadinIcon.ARROW_DOWN.create(), e -> move(body, index, 1));
        down.setId("block-" + index + "-down");
        Button delete = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> {
            doc.getBlocks().remove(index);
            if (doc.getBlocks().isEmpty()) {
                doc.getBlocks().add(BlockDoc.of(BlockType.PARAGRAPH, ""));
            }
            save();
            renderBlocks(body);
        });
        delete.setId("block-" + index + "-delete");
        for (Button b : new Button[]{kind, up, down, delete}) {
            b.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        }
        HorizontalLayout row = new HorizontalLayout(text, kind, up, down, delete);
        row.setWidthFull();
        row.setFlexGrow(1, text);
        return row;
    }

    private void addBlock(final VerticalLayout body, final int at) {
        doc.getBlocks().add(Math.min(at, doc.getBlocks().size()), BlockDoc.of(BlockType.PARAGRAPH, ""));
        renderBlocks(body);
        body.getChildren().skip(at).findFirst().ifPresent(row -> row.getChildren().findFirst()
                .filter(TextArea.class::isInstance).map(TextArea.class::cast).ifPresent(TextArea::focus));
    }

    private void move(final VerticalLayout body, final int index, final int delta) {
        int target = index + delta;
        List<BlockDoc> blocks = doc.getBlocks();
        if (target < 0 || target >= blocks.size()) {
            return;
        }
        BlockDoc moved = blocks.remove(index);
        blocks.add(target, moved);
        save();
        renderBlocks(body);
    }

    private void renderPractice(final VerticalLayout body) {
        body.removeAll();
        List<ColumnCopy> columns = doc.getColumns();
        Div table = new Div();
        table.setId("practiceTable");
        table.addClassName("practice-table");
        table.getStyle().set("display", "grid").set("gap", "var(--lumo-space-s, 0.5rem)").set("width", "100%")
                .set("grid-template-columns", "2.5em repeat(" + Math.max(1, columns.size()) + ", minmax(10em, 1fr))");
        table.add(new Span(""));
        for (ColumnCopy column : columns) {
            Span head = new Span(column.getTitle());
            head.getStyle().set("font-weight", "600");
            if (column.getHint() != null && !column.getHint().isBlank()) {
                head.getElement().setAttribute("title", column.getHint());
            }
            table.add(head);
        }
        List<List<String>> rows = doc.getRows();
        for (int r = 0; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            table.add(new Span(String.valueOf(r + 1)));
            for (int c = 0; c < columns.size(); c++) {
                while (row.size() <= c) {
                    row.add("");
                }
                final int col = c;
                TextArea cell = new TextArea();
                cell.setId("cell-" + r + "-" + c);
                cell.setWidthFull();
                cell.setValue(row.get(c) == null ? "" : row.get(c));
                cell.setPlaceholder(columns.get(c).getHint() == null ? "" : columns.get(c).getHint());
                cell.setValueChangeMode(ValueChangeMode.LAZY);
                cell.setValueChangeTimeout(AUTOSAVE_MS);
                cell.addClassName("diary-block");
                diaryText(cell);
                cell.addValueChangeListener(e -> {
                    row.set(col, e.getValue());
                    save();
                });
                table.add(cell);
            }
        }
        body.add(table);
        if (doc.getRowCount() == null) {
            Button addRow = new Button(message("addRow"), VaadinIcon.PLUS.create(), e -> {
                entryService.addRow(doc);
                save();
                renderPractice(body);
            });
            addRow.setId("addRowButton");
            addRow.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            body.add(addRow);
        }
    }

    private void save() {
        if (doc == null) {
            return;
        }
        if (!blind && !vaultService.isUnlocked()) {
            return; // hidden meanwhile: nothing is shown, nothing is written
        }
        if (blind && vaultService.isUnlocked()) {
            blind = false; // opened in another tab meanwhile: the cache knows this document from now on
        }
        try {
            cache.save(doc);
            status.setText(messages.formatMessage(getClass(), "saved", LocalTime.now().format(TIME)));
        } catch (com.company.diary.doc.DocumentConflictException e) {
            notifications.create(message("conflict")).withType(Notifications.Type.WARNING).show();
            status.setText(message("notSaved"));
        } catch (com.company.diary.doc.DocumentGoneException e) {
            doc = null;
            notifications.create(message("gone")).withType(Notifications.Type.WARNING).show();
            getUI().ifPresent(ui -> ui.navigate("entries"));
        }
    }

    private static void diaryText(final com.vaadin.flow.component.Component field) {
        field.getElement().setAttribute("spellcheck", "false");
        field.getElement().setAttribute("autocomplete", "off");
        field.getElement().setAttribute("translate", "no");
        field.getElement().setAttribute("autocorrect", "off");
    }

    private static Optional<UUID> parse(final String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }
}
