package com.company.diary.view.practice;

import com.company.diary.entity.Entry;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import com.company.diary.practice.PracticeService;
import com.company.diary.practice.PracticeTab;
import com.company.diary.view.entry.EntryDetailView;
import com.company.diary.view.main.MainView;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The practice library as cards: built-in, shared by others, and own templates.
 */
@Route(value = "practices", layout = MainView.class)
@ViewController(id = "PracticeTemplate.library")
@ViewDescriptor(path = "practice-library-view.xml")
public class PracticeLibraryView extends StandardView {

    @ViewComponent
    private Tabs tabs;
    @ViewComponent
    private Tab tabShared;
    @ViewComponent
    private Tab tabMine;
    @ViewComponent
    private Div cards;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private PracticeService practiceService;
    @Autowired
    private ViewNavigators viewNavigators;
    @Autowired
    private CurrentAuthentication currentAuthentication;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;

    private PracticeTab current = PracticeTab.BUILT_IN;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        tabs.addSelectedChangeListener(e -> showTab(
                e.getSelectedTab() == tabShared ? PracticeTab.SHARED
                        : e.getSelectedTab() == tabMine ? PracticeTab.MINE : PracticeTab.BUILT_IN));
        showTab(PracticeTab.BUILT_IN);
    }

    /** Public for UI tests. */
    public void showTab(final PracticeTab tab) {
        current = tab;
        cards.removeAll();
        for (PracticeTemplate template : practiceService.library(tab)) {
            cards.add(card(template));
        }
    }

    private Div card(final PracticeTemplate template) {
        Div card = new Div();
        card.setId("card-" + template.getId());
        card.addClassName("practice-card");
        card.add(new H3(practiceService.displayName(template)));
        String description = practiceService.description(template);
        if (description != null && !description.isBlank()) {
            card.add(new Paragraph(description));
        }
        card.add(new Span(practiceService.activeColumns(template).stream()
                .map(practiceService::columnTitle).collect(Collectors.joining(" · "))));
        if (current == PracticeTab.SHARED && template.getOwner() != null) {
            card.add(new Paragraph(messageBundle.formatMessage("author", template.getOwner().getDisplayName())));
        }

        HorizontalLayout actions = new HorizontalLayout();
        Button fill = new Button(messageBundle.getMessage("fill"), e -> fill(template));
        fill.setId("fill-" + template.getId());
        fill.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        actions.add(fill);
        if (isMine(template)) {
            Button edit = new Button(messageBundle.getMessage("edit"), e -> edit(template));
            edit.setId("edit-" + template.getId());
            Button delete = new Button(messageBundle.getMessage("delete"), e -> confirmDelete(template));
            delete.setId("delete-" + template.getId());
            actions.add(edit, delete);
        } else {
            Button copy = new Button(messageBundle.getMessage("copy"), e -> copy(template));
            copy.setId("copy-" + template.getId());
            actions.add(copy);
        }
        card.add(actions);
        return card;
    }

    private boolean isMine(final PracticeTemplate template) {
        return template.getOwner() != null
                && Objects.equals(template.getOwner().getId(), ((User) currentAuthentication.getUser()).getId());
    }

    private void fill(final PracticeTemplate template) {
        viewNavigators.detailView(this, Entry.class)
                .newEntity()
                .withQueryParameters(QueryParameters.of(EntryDetailView.TEMPLATE_PARAM, template.getId().toString()))
                .navigate();
    }

    private void copy(final PracticeTemplate template) {
        practiceService.copyToMine(template);
        notifications.show(messageBundle.getMessage("copied"));
        showTab(current);
    }

    private void edit(final PracticeTemplate template) {
        viewNavigators.detailView(this, PracticeTemplate.class).editEntity(template).navigate();
    }

    private void confirmDelete(final PracticeTemplate template) {
        dialogs.createOptionDialog()
                .withHeader(messageBundle.getMessage("deleteHeader"))
                .withText(messageBundle.getMessage("deleteText"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> {
                            boolean deleted = practiceService.deleteOrArchive(template);
                            notifications.show(messageBundle.getMessage(deleted ? "deleted" : "archived"));
                            showTab(current);
                        }),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    @Subscribe(id = "createTemplateButton", subject = "clickListener")
    public void onCreateTemplateButtonClick(final ClickEvent<JmixButton> event) {
        viewNavigators.detailView(this, PracticeTemplate.class).newEntity().navigate();
    }
}
