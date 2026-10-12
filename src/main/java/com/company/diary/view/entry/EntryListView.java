package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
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

    @Autowired
    private EntrySearchService searchService;
    @Autowired
    private ViewNavigators viewNavigators;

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
        return searchService.search(searchField.getValue(), first, max);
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
