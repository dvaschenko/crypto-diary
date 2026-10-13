package com.company.diary.view.common;

import com.company.diary.doc.DocumentService;
import com.company.diary.view.mood.MoodDialogs;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import io.jmix.core.Messages;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;


import java.util.ArrayList;
import java.util.List;

/**
 * What a diary screen shows while the diary is hidden: nothing to read, an "Open" button and
 * buttons to write blind.
 */
@org.springframework.stereotype.Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class HiddenDiaryPanel {

    private static final String GROUP = "com.company.diary.view.common";

    private final Messages messages;
    private final VaultDialogs vaultDialogs;
    private final DocumentService documents;
    private final MoodDialogs moodDialogs;
    private final List<BlindAction> extraActions = new ArrayList<>();

    /** A blind-write button contributed by another area (mood check-in). */
    public interface BlindAction {
        Component create();
    }

    public HiddenDiaryPanel(final Messages messages, final VaultDialogs vaultDialogs, final DocumentService documents,
                            final MoodDialogs moodDialogs) {
        this.messages = messages;
        this.vaultDialogs = vaultDialogs;
        this.documents = documents;
        this.moodDialogs = moodDialogs;
    }

    public HiddenDiaryPanel withAction(final BlindAction action) {
        extraActions.add(action);
        return this;
    }

    public VerticalLayout create(final Runnable onOpened) {
        Button open = new Button(msg("open"), VaadinIcon.LOCK.create(), e -> vaultDialogs.ensureUnlocked(onOpened));
        open.setId("hidden-open");
        open.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button entry = new Button(msg("newEntry"), VaadinIcon.PENCIL.create(),
                e -> UI.getCurrent().navigate("entries/new"));
        entry.setId("hidden-new-entry");
        Button practice = new Button(msg("newPractice"), VaadinIcon.CLIPBOARD_TEXT.create(),
                e -> UI.getCurrent().navigate("practices"));
        practice.setId("hidden-new-practice");
        Button mood = new Button(msg("newMood"), VaadinIcon.SMILEY_O.create(), e -> moodDialogs.open(null, () -> {
        }));
        mood.setId("hidden-new-mood");
        HorizontalLayout blind = new HorizontalLayout(entry, practice, mood);
        extraActions.forEach(a -> blind.add(a.create()));
        Paragraph count = new Paragraph(messages.formatMessage(GROUP, "count", documents.count()));
        count.setId("hidden-count");
        VerticalLayout panel = new VerticalLayout(new H2(msg("header")), new Paragraph(msg("text")), open,
                new Paragraph(msg("blind")), blind, count);
        panel.setId("hidden-panel");
        panel.setPadding(false);
        panel.setAlignItems(FlexComponent.Alignment.START);
        return panel;
    }

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
