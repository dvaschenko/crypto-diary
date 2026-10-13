package com.company.diary.view.mood;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.Entry;
import com.company.diary.mood.MoodService;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Content of the quick check-in dialog: score 1–5, tag chips (plus an own one), a note that can be locked.
 */
public class MoodCheckInForm extends VerticalLayout {

    static final String GROUP = "com.company.diary.view.mood";

    private final MoodService moodService;
    private final VaultDialogs vaultDialogs;
    private final Messages messages;
    private final Notifications notifications;
    private final Entry entry;
    private final Runnable onSaved;

    private final Button[] scoreButtons = new Button[5];
    private final FlexLayout tagsBox = new FlexLayout();
    private final Map<UUID, Button> tagButtons = new HashMap<>();
    private final Set<EmotionTag> selected = new LinkedHashSet<>();
    private final TextField newTag = new TextField();
    private final TextArea note = new TextArea();
    private final Checkbox lock = new Checkbox();
    private Integer score;

    public MoodCheckInForm(final MoodService moodService, final VaultDialogs vaultDialogs, final Messages messages,
                           final Notifications notifications, @Nullable final Entry entry,
                           final Runnable onSaved, final Runnable onCancel) {
        this.moodService = moodService;
        this.vaultDialogs = vaultDialogs;
        this.messages = messages;
        this.notifications = notifications;
        this.entry = entry;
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
        tagsBox.getStyle().set("gap", "var(--lumo-space-xs)");
        moodService.availableTags().forEach(this::addChip);

        newTag.setId("mood-new-tag");
        newTag.setPlaceholder(msg("checkIn.newTag"));
        newTag.setMaxLength(64);
        Button addTag = new Button(VaadinIcon.PLUS.create(), e -> addOwnTag());
        addTag.setId("mood-add-tag");
        addTag.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        HorizontalLayout newTagRow = new HorizontalLayout(newTag, addTag);
        newTagRow.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);

        note.setId("mood-note");
        note.setLabel(msg("checkIn.note"));
        note.setWidthFull();
        lock.setId("mood-note-lock");
        lock.setLabel(msg("checkIn.lockNote"));

        Button save = new Button(msg("checkIn.save"), e -> save());
        save.setId("mood-save");
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button(msg("checkIn.cancel"), e -> onCancel.run());
        cancel.setId("mood-cancel");

        add(scores, tagsBox, newTagRow, note, lock, new HorizontalLayout(save, cancel));
    }

    public void selectScore(final int value) {
        score = value;
        for (int i = 0; i < scoreButtons.length; i++) {
            setPrimary(scoreButtons[i], i + 1 == value);
        }
    }

    public void toggleTag(final EmotionTag tag) {
        Button chip = tagButtons.get(tag.getId());
        if (chip == null) {
            chip = addChip(tag);
        }
        boolean wasSelected = selected.removeIf(t -> t.getId().equals(tag.getId()));
        if (!wasSelected) {
            selected.add(tag);
        }
        setPrimary(chip, !wasSelected);
    }

    /** Saves the check-in; a locked note first asks for the secret password if the diary is closed. */
    public void save() {
        if (score == null) {
            notifications.create(msg("checkIn.scoreRequired")).show();
            return;
        }
        Runnable doSave = () -> {
            moodService.checkIn(score, selected, note.getValue(), lock.getValue(), entry);
            onSaved.run();
        };
        if (lock.getValue() && !note.getValue().isBlank()) {
            vaultDialogs.ensureUnlocked(doSave);
        } else {
            doSave.run();
        }
    }

    private void addOwnTag() {
        moodService.findOrCreateTag(newTag.getValue()).ifPresent(tag -> {
            if (selected.stream().noneMatch(t -> t.getId().equals(tag.getId()))) {
                toggleTag(tag);
            }
            newTag.clear();
        });
    }

    private Button addChip(final EmotionTag tag) {
        Button chip = new Button(moodService.tagName(tag));
        chip.setId("mood-tag-" + (tag.getCode() != null ? tag.getCode() : tag.getId().toString()));
        chip.addThemeVariants(ButtonVariant.LUMO_SMALL);
        chip.addClickListener(e -> toggleTag(tag));
        tagButtons.put(tag.getId(), chip);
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

    private String msg(final String key) {
        return messages.getMessage(GROUP, key);
    }
}
