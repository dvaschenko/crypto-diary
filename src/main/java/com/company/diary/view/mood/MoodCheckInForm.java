package com.company.diary.view.mood;

import com.company.diary.mood.MoodInvalidException;
import com.company.diary.mood.MoodService;
import com.company.diary.mood.TagChoice;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import io.jmix.core.Messages;
import io.jmix.flowui.Notifications;
import org.springframework.lang.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "How am I now": score 1–5, emotion tags, a note. Sealed like everything else, so it works blind too.
 * New own tags are created only when the check-in is saved.
 */
public class MoodCheckInForm extends VerticalLayout {

    static final String GROUP = "com.company.diary.view.mood";

    private final MoodService moodService;
    private final Messages messages;
    private final Notifications notifications;
    private final UUID entryId;
    private final Runnable onSaved;
    private final Button[] scoreButtons = new Button[5];
    private final FlexLayout tagsBox = new FlexLayout();
    private final Map<String, Button> chips = new HashMap<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private final List<String> newTagNames = new ArrayList<>();
    private final TextField newTag = new TextField();
    private final TextArea note = new TextArea();
    private final Button save = new Button();
    private Integer score;

    public MoodCheckInForm(final MoodService moodService, final Messages messages, final Notifications notifications,
                           final boolean blind, @Nullable final UUID entryId, final Runnable onSaved,
                           final Runnable onCancel) {
        this.moodService = moodService;
        this.messages = messages;
        this.notifications = notifications;
        this.entryId = entryId;
        this.onSaved = onSaved;
        setPadding(false);
        setWidth("28em");

        HorizontalLayout scores = new HorizontalLayout();
        for (int i = 1; i <= 5; i++) {
            int value = i;
            Button b = new Button(String.valueOf(i), e -> selectScore(value));
            b.setId("mood-score-" + i);
            b.setTooltipText(msg("score." + i));
            b.addThemeVariants(ButtonVariant.LUMO_LARGE);
            scoreButtons[i - 1] = b;
            scores.add(b);
        }
        tagsBox.setFlexWrap(FlexLayout.FlexWrap.WRAP);
        tagsBox.getStyle().set("gap", "var(--lumo-space-xs, 0.25rem)");
        moodService.availableTags().forEach(t -> addChip(t.key(), t.name()));

        newTag.setId("mood-new-tag");
        newTag.setPlaceholder(msg("checkIn.newTag"));
        newTag.setMaxLength(MoodService.MAX_TAG_NAME);
        noLeaks(newTag);
        Button addTag = new Button(VaadinIcon.PLUS.create(), e -> addNewTag());
        addTag.setId("mood-add-tag");
        addTag.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        HorizontalLayout newTagRow = new HorizontalLayout(newTag, addTag);
        newTagRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);

        note.setId("mood-note");
        note.setLabel(msg("checkIn.note"));
        note.setWidthFull();
        noLeaks(note);

        save.setText(msg("checkIn.save"));
        save.setId("mood-save");
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        save.setDisableOnClick(true); // a double click must not make two check-ins
        save.addClickListener(e -> save());
        Button cancel = new Button(msg("checkIn.cancel"), e -> onCancel.run());
        cancel.setId("mood-cancel");

        if (blind) {
            Paragraph note = new Paragraph(msg("checkIn.blind"));
            note.setId("mood-blind-note");
            note.addClassName("diary-warning");
            add(note);
        }
        add(scores, tagsBox, newTagRow, note, new HorizontalLayout(save, cancel));
    }

    public void selectScore(final int value) {
        score = value;
        for (int i = 0; i < scoreButtons.length; i++) {
            setPrimary(scoreButtons[i], i + 1 == value);
        }
    }

    public void toggleTag(final String key) {
        Button chip = chips.get(key);
        boolean wasSelected = selected.remove(key);
        if (!wasSelected) {
            selected.add(key);
        }
        if (chip != null) {
            setPrimary(chip, !wasSelected);
        }
    }

    public void save() {
        if (score == null) {
            notifications.create(msg("checkIn.scoreRequired")).show();
            save.setEnabled(true);
            return;
        }
        try {
            List<String> tags = new ArrayList<>(selected.stream().filter(k -> !k.startsWith("new:")).toList());
            for (String name : newTagNames) {
                moodService.findOrCreateTag(name).filter(k -> !tags.contains(k)).ifPresent(tags::add);
            }
            moodService.checkIn(score, tags, note.getValue(), entryId);
            onSaved.run();
        } catch (MoodInvalidException e) {
            notifications.create(msg("checkIn.invalid")).withType(Notifications.Type.WARNING).show();
            save.setEnabled(true);
        }
    }

    private void addNewTag() {
        String name = newTag.getValue().strip();
        if (name.isEmpty()) {
            return;
        }
        // an existing tag with this name is just selected
        String existing = moodService.availableTags().stream()
                .filter(t -> t.name().equalsIgnoreCase(name)).map(TagChoice::key).findFirst().orElse(null);
        if (existing != null) {
            if (!selected.contains(existing)) {
                toggleTag(existing);
            }
        } else if (newTagNames.stream().noneMatch(name::equalsIgnoreCase)) {
            newTagNames.add(name);
            String key = "new:" + name;
            Button chip = addChip(key, name);
            selected.add(key);
            setPrimary(chip, true);
            chip.addClickListener(e -> {
                newTagNames.remove(name);
                selected.remove(key);
                tagsBox.remove(chip);
            });
        }
        newTag.clear();
    }

    private Button addChip(final String key, final String name) {
        Button chip = new Button(name);
        chip.setId("mood-tag-" + key.replace(':', '-'));
        chip.addThemeVariants(ButtonVariant.LUMO_SMALL);
        if (!key.startsWith("new:")) {
            chip.addClickListener(e -> toggleTag(key));
        }
        chips.put(key, chip);
        tagsBox.add(chip);
        return chip;
    }

    private static void setPrimary(final Button button, final boolean primary) {
        if (primary) {
            button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        } else {
            button.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
        }
    }

    private static void noLeaks(final com.vaadin.flow.component.Component field) {
        field.getElement().setAttribute("spellcheck", "false");
        field.getElement().setAttribute("autocomplete", "off");
        field.getElement().setAttribute("translate", "no");
    }

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
