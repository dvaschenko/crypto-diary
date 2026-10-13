package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entry.EntryFilter;
import com.company.diary.practice.PracticeService;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import io.jmix.core.Messages;
import com.company.diary.entry.EntrySearchService;
import com.company.diary.view.main.MainView;
import com.company.diary.view.practice.PracticeLibraryView;
import com.vaadin.flow.component.ClickEvent;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.kit.component.button.JmixButton;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.renderer.TextRenderer;
import com.vaadin.flow.router.Route;
import io.jmix.core.LoadContext;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Route(value = "entries", layout = MainView.class)
@ViewController(id = "Entry.list")
@ViewDescriptor(path = "entry-list-view.xml")
@LookupComponent("entriesDataGrid")
@DialogMode(width = "64em")
public class EntryListView extends StandardListView<Entry> {

    private static final int PREVIEW_LENGTH = 80;
    private static final int DEFAULT_PAGE = 200;

    @ViewComponent
    private TypedTextField<String> searchField;
    @ViewComponent
    private CollectionLoader<Entry> entriesDl;
    @ViewComponent
    private DatePicker fromField;
    @ViewComponent
    private DatePicker toField;
    @ViewComponent
    private ComboBox<EntryKind> kindField;
    @ViewComponent
    private ComboBox<PracticeTemplate> templateField;

    @Autowired
    private EntrySearchService searchService;
    @Autowired
    private ViewNavigators viewNavigators;
    @Autowired
    private PracticeService practiceService;
    @Autowired
    private Messages messages;

    @Subscribe
    public void onInit(final InitEvent event) {
        kindField.setItems(EntryKind.values());
        kindField.setItemLabelGenerator(messages::getMessage);
        templateField.setItems(searchService.usedTemplates());
        templateField.setItemLabelGenerator(practiceService::displayName);
        fromField.addValueChangeListener(e -> entriesDl.load());
        toField.addValueChangeListener(e -> entriesDl.load());
        kindField.addValueChangeListener(e -> entriesDl.load());
        templateField.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                kindField.setValue(EntryKind.PRACTICE);
            }
            entriesDl.load();
        });
    }

    @Subscribe(id = "newPracticeButton", subject = "clickListener")
    public void onNewPracticeButtonClick(final ClickEvent<JmixButton> event) {
        viewNavigators.view(this, PracticeLibraryView.class).navigate();
    }

    @Subscribe("searchField")
    public void onSearchFieldValueChange(
            final AbstractField.ComponentValueChangeEvent<TypedTextField<String>, String> event) {
        entriesDl.load();
    }

    @Install(to = "entriesDl", target = Target.DATA_LOADER)
    private List<Entry> entriesDlLoadDelegate(final LoadContext<Entry> loadContext) {
        LoadContext.Query query = loadContext.getQuery();
        int first = query == null ? 0 : query.getFirstResult();
        int max = query == null || query.getMaxResults() == 0 ? DEFAULT_PAGE : query.getMaxResults();
        return searchService.search(new EntryFilter(searchField.getValue(), fromField.getValue(), toField.getValue(),
                kindField.getValue(), templateField.getValue()), first, max);
    }

    @Supply(to = "entriesDataGrid.preview", subject = "renderer")
    private Renderer<Entry> previewRenderer() {
        return new TextRenderer<>(this::preview);
    }

    private String preview(final Entry entry) {
        if (entry.getBlocks() == null) {
            return "";
        }
        return entry.getBlocks().stream()
                .sorted(Comparator.comparing(Block::getPosition))
                .map(b -> Boolean.TRUE.equals(b.getContent().getLocked()) ? "🔒" : b.getContent().getPlain())
                .filter(s -> s != null && !s.isBlank())
                .findFirst()
                .map(s -> s.length() > PREVIEW_LENGTH ? s.substring(0, PREVIEW_LENGTH) + "…" : s)
                .orElse("");
    }
}
