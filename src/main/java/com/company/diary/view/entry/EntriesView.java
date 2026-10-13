package com.company.diary.view.entry;

import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.entity.EntryKind;
import com.company.diary.entry.EntryFilter;
import com.company.diary.entry.EntryService;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.common.HiddenDiaryPanel;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * The diary: entries and practices of the opened diary, newest first; or the hidden panel.
 */
@Route(value = "entries", layout = MainView.class)
@ViewController(id = "Entries")
@ViewDescriptor(path = "entries-view.xml")
public class EntriesView extends StandardView {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    @ViewComponent
    private VerticalLayout content;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private DiaryCache cache;
    @Autowired
    private EntryService entryService;
    @Autowired
    private ObjectProvider<HiddenDiaryPanel> hiddenPanels;
    @Autowired
    private Messages messages;
    @Autowired
    private Dialogs dialogs;

    private final TextField searchField = new TextField();
    private final DatePicker fromField = new DatePicker();
    private final DatePicker toField = new DatePicker();
    private final ComboBox<EntryKind> kindField = new ComboBox<>();
    private final ComboBox<String> templateField = new ComboBox<>();
    private final Checkbox trashField = new Checkbox();
    private final Grid<EntryDoc> grid = new Grid<>();
    private final Span brokenHint = new Span();
    private final Button purgeButton = new Button();
    private List<EntryDoc> shown = List.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        searchField.setId("searchField");
        searchField.setPlaceholder(message("search"));
        searchField.setClearButtonVisible(true);
        searchField.setValueChangeMode(ValueChangeMode.LAZY);
        searchField.setWidth("18em");
        noLeaks(searchField);
        fromField.setId("fromField");
        fromField.setPlaceholder(message("filter.from"));
        fromField.setClearButtonVisible(true);
        fromField.setWidth("10em");
        toField.setId("toField");
        toField.setPlaceholder(message("filter.to"));
        toField.setClearButtonVisible(true);
        toField.setWidth("10em");
        kindField.setId("kindField");
        kindField.setPlaceholder(message("filter.kind"));
        kindField.setItems(EntryKind.values());
        kindField.setItemLabelGenerator(messages::getMessage);
        kindField.setClearButtonVisible(true);
        kindField.setWidth("10em");
        templateField.setId("templateField");
        templateField.setPlaceholder(message("filter.template"));
        templateField.setClearButtonVisible(true);
        templateField.setWidth("14em");
        trashField.setId("trashField");
        trashField.setLabel(message("trash"));
        searchField.addValueChangeListener(e -> refreshList());
        fromField.addValueChangeListener(e -> refreshList());
        toField.addValueChangeListener(e -> refreshList());
        kindField.addValueChangeListener(e -> refreshList());
        templateField.addValueChangeListener(e -> {
            if (e.getValue() != null && kindField.getValue() != EntryKind.PRACTICE) {
                kindField.setValue(EntryKind.PRACTICE); // reloads the list itself
            } else {
                refreshList();
            }
        });
        trashField.addValueChangeListener(e -> {
            purgeButton.setVisible(e.getValue());
            refreshList();
        });
        purgeButton.setId("purgeButton");
        purgeButton.setText(message("purge"));
        purgeButton.setIcon(VaadinIcon.TRASH.create());
        purgeButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        purgeButton.setVisible(false);
        purgeButton.addClickListener(e -> confirmPurge());

        grid.setId("entriesGrid");
        grid.addClassName("diary-sensitive");
        grid.setAllRowsVisible(true);
        grid.addColumn(e -> e.getDate() == null ? "" : DATE.format(e.getDate()))
                .setHeader(message("col.date")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(entryService::displayTitle).setHeader(message("col.title"));
        grid.addColumn(entryService::preview).setHeader(message("col.preview")).setFlexGrow(2);
        grid.addComponentColumn(this::trashActions).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(e -> {
            if (!e.getItem().isTrashed()) {
                getUI().ifPresent(ui -> ui.navigate("entries/" + e.getItem().getId()));
            }
        });
        brokenHint.setId("brokenHint");
        brokenHint.addClassName("diary-warning");
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        render();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        render();
    }

    /** Entries currently in the list, for tests. */
    List<EntryDoc> shownEntries() {
        return shown;
    }

    private void render() {
        content.removeAll();
        if (!vaultService.isUnlocked()) {
            shown = List.of();
            grid.setItems(List.of()); // nothing decrypted stays in the component
            searchField.clear();
            templateField.setItems(List.of());
            content.add(hiddenPanels.getObject().create(this::render));
            return;
        }
        Button newEntry = new Button(message("newEntry"), VaadinIcon.PLUS.create(),
                e -> getUI().ifPresent(ui -> ui.navigate("entries/new")));
        newEntry.setId("newEntryButton");
        newEntry.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button newPractice = new Button(message("newPractice"), VaadinIcon.CLIPBOARD_TEXT.create(),
                e -> getUI().ifPresent(ui -> ui.navigate("practices")));
        newPractice.setId("newPracticeButton");
        HorizontalLayout toolbar = new HorizontalLayout(searchField, fromField, toField, kindField, templateField,
                trashField, purgeButton, newEntry, newPractice);
        toolbar.setWrap(true);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        Map<String, String> templates = entryService.usedTemplates();
        templateField.setItems(templates.keySet());
        templateField.setItemLabelGenerator(k -> templates.getOrDefault(k, k));
        int broken = cache.broken().size();
        brokenHint.setText(broken == 0 ? "" : messages.formatMessage(getClass(), "broken", broken));
        brokenHint.setVisible(broken > 0);
        content.add(toolbar, brokenHint, grid);
        refreshList();
    }

    private void refreshList() {
        if (!vaultService.isUnlocked()) {
            return;
        }
        shown = entryService.list(new EntryFilter(searchField.getValue(), fromField.getValue(), toField.getValue(),
                kindField.getValue(), templateField.getValue(), trashField.getValue()));
        grid.setItems(shown);
    }

    private HorizontalLayout trashActions(final EntryDoc entry) {
        HorizontalLayout actions = new HorizontalLayout();
        if (entry.isTrashed()) {
            Button restore = new Button(VaadinIcon.ARROW_BACKWARD.create(), e -> {
                entryService.restore(entry.getId());
                refreshList();
            });
            restore.setTooltipText(message("restore"));
            restore.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            actions.add(restore);
        }
        return actions;
    }

    /** Diary text must not go to spell checkers, translators or form history. */
    static void noLeaks(final com.vaadin.flow.component.Component field) {
        field.getElement().setAttribute("spellcheck", "false");
        field.getElement().setAttribute("autocomplete", "off");
        field.getElement().setAttribute("translate", "no");
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }

    private void confirmPurge() {
        dialogs.createOptionDialog()
                .withHeader(message("purge.header"))
                .withText(message("purge.text"))
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(e -> {
                    entryService.purgeTrash();
                    refreshList();
                }), new DialogAction(DialogAction.Type.NO))
                .open();
    }
}
