package com.company.diary.view.practice;

import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.practice.PracticeService;
import com.company.diary.practice.PracticeTab;
import com.company.diary.practice.TemplateService;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The practice library: built-in templates, templates shared by others, my private templates.
 * Built-in and shared ones can be filled even while the diary is hidden (blind).
 */
@Route(value = "practices", layout = MainView.class)
@ViewController(id = "Practices")
@ViewDescriptor(path = "practices-view.xml")
public class PracticesView extends StandardView {

    @ViewComponent
    private VerticalLayout content;

    @Autowired
    private PracticeService practiceService;
    @Autowired
    private TemplateService templateService;
    @Autowired
    private DiaryCache cache;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private Messages messages;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;

    private final Tabs tabs = new Tabs();
    private final Tab builtIn = new Tab();
    private final Tab shared = new Tab();
    private final Tab mine = new Tab();
    private final Div cards = new Div();

    @Subscribe
    public void onInit(final InitEvent event) {
        builtIn.setLabel(message("tab.builtIn"));
        builtIn.setId("tab-builtIn");
        shared.setLabel(message("tab.shared"));
        shared.setId("tab-shared");
        mine.setLabel(message("tab.mine"));
        mine.setId("tab-mine");
        tabs.add(builtIn, shared, mine);
        tabs.addSelectedChangeListener(e -> render());
        cards.setId("practiceCards");
        cards.addClassName("practice-cards");
        content.add(tabs, cards);
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        render();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        render();
    }

    /** Selects a tab, for tests. */
    void showTab(final PracticeTab tab) {
        tabs.setSelectedTab(tab == PracticeTab.BUILT_IN ? builtIn : tab == PracticeTab.SHARED ? shared : mine);
        render();
    }

    private void render() {
        cards.removeAll();
        if (tabs.getSelectedTab() == mine) {
            renderMine();
        } else {
            PracticeTab tab = tabs.getSelectedTab() == shared ? PracticeTab.SHARED : PracticeTab.BUILT_IN;
            List<PracticeTemplate> templates = practiceService.library(tab);
            if (templates.isEmpty()) {
                cards.add(new Paragraph(message(tab == PracticeTab.SHARED ? "empty.shared" : "empty.builtIn")));
            }
            templates.forEach(t -> cards.add(openCard(t, tab)));
        }
    }

    private void renderMine() {
        if (!vaultService.isUnlocked()) {
            Button open = new Button(message("openForMine"), VaadinIcon.LOCK.create(),
                    e -> vaultDialogs.ensureUnlocked(this::render));
            open.setId("mine-open");
            cards.add(new Paragraph(message("mineHidden")), open);
            return;
        }
        Button create = new Button(message("createTemplate"), VaadinIcon.PLUS.create(),
                e -> navigate("templates/new"));
        create.setId("createTemplateButton");
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        cards.add(create);
        cache.templates().stream().filter(t -> !t.isTrashed()).forEach(t -> cards.add(ownCard(t)));
    }

    private Component openCard(final PracticeTemplate t, final PracticeTab tab) {
        String code = t.getCode() != null ? t.getCode() : t.getId().toString();
        Button fill = new Button(message("fill"), e -> fillFrom(t.getId()));
        fill.setId("fill-" + code);
        fill.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button copy = new Button(message("copy"), e -> vaultDialogs.ensureUnlocked(() -> {
            TemplateDoc doc = templateService.copyToMine(t);
            notifications.create(message("copied")).show();
            navigate("templates/" + doc.getId());
        }));
        copy.setId("copy-" + code);
        Div card = card(practiceService.displayName(t), practiceService.description(t),
                practiceService.activeColumns(t).stream().map(practiceService::columnTitle)
                        .collect(Collectors.joining(" · ")),
                t.getRowCount(), new HorizontalLayout(fill, copy));
        if (tab == PracticeTab.SHARED && t.getOwner() != null) {
            card.addComponentAtIndex(1, new Span(messages.formatMessage(getClass(), "author",
                    t.getOwner().getUsername())));
        }
        return card;
    }

    private Component ownCard(final TemplateDoc t) {
        String id = t.getId().toString();
        // own templates are private: blurred in full paranoid mode
        Button fill = new Button(message("fill"), e -> fillFrom(t.getId()));
        fill.setId("fill-" + id);
        fill.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button edit = new Button(message("edit"), e -> navigate("templates/" + t.getId()));
        edit.setId("edit-" + id);
        Button share = new Button(message(t.getSharedCopyId() == null ? "share" : "unshare"), e -> {
            if (t.getSharedCopyId() == null) {
                dialogs.createOptionDialog()
                        .withHeader(message("share.header"))
                        .withText(message("share.text"))
                        .withActions(new DialogAction(DialogAction.Type.YES).withHandler(x -> {
                            templateService.share(t);
                            render();
                        }), new DialogAction(DialogAction.Type.NO))
                        .open();
            } else {
                templateService.unshare(t);
                render();
            }
        });
        share.setId("share-" + id);
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> dialogs.createOptionDialog()
                .withHeader(message("deleteHeader"))
                .withText(message("deleteText"))
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(x -> {
                    templateService.delete(t);
                    render();
                }), new DialogAction(DialogAction.Type.NO))
                .open());
        delete.setId("delete-" + id);
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        Div card = card(t.getName(), t.getDescription(), t.getColumns().stream().filter(c -> !c.isArchived())
                .map(c -> c.getTitle()).collect(Collectors.joining(" · ")), t.getRowCount(),
                new HorizontalLayout(fill, edit, share, delete));
        card.addClassName("diary-sensitive");
        if (t.getSharedCopyId() != null) {
            Span sharedNote = new Span(message("sharedNote"));
            sharedNote.addClassName("diary-warning");
            card.addComponentAtIndex(1, sharedNote);
        }
        return card;
    }

    private Div card(final String name, final String description, final String columns, final Integer rows,
                     final Component actions) {
        Div card = new Div();
        card.addClassName("practice-card");
        card.add(new H4(name));
        if (description != null && !description.isBlank()) {
            card.add(new Paragraph(description));
        }
        Paragraph cols = new Paragraph(columns);
        cols.getStyle().set("color", "var(--lumo-secondary-text-color)");
        card.add(cols);
        card.add(new Paragraph(rows == null ? message("rows.free")
                : messages.formatMessage(getClass(), "rows.fixed", rows)));
        card.add(actions);
        return card;
    }

    private void fillFrom(final java.util.UUID templateId) {
        getUI().ifPresent(ui -> ui.navigate("entries/new",
                com.vaadin.flow.router.QueryParameters.of("template", templateId.toString())));
    }

    private void navigate(final String location) {
        getUI().ifPresent(ui -> ui.navigate(location));
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }
}
