package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.SecretText;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;

/**
 * One block row. The plaintext of a locked block lives only in this editor's TextArea.
 */
public class BlockEditor extends HorizontalLayout {

    public interface Callbacks {
        /** Text typed by the user; the editor already shows it. */
        void textChanged(BlockEditor editor, String text);

        void toggleLock(BlockEditor editor);

        void reveal(BlockEditor editor);

        void move(BlockEditor editor, int delta);

        void remove(BlockEditor editor);
    }

    private static final int AUTOSAVE_DELAY_MS = 3000;

    private final Block block;
    private final TextArea text = new TextArea();
    private final Span hidden = new Span();
    private final Button reveal = new Button();
    private final Button lock = new Button();
    private final Button delete;
    private boolean revealed;
    private boolean settingValue;

    public BlockEditor(final Block block, final String hiddenLabel, final String revealLabel,
                       final String lostLabel, final Callbacks callbacks) {
        this.block = block;
        text.setWidthFull();
        text.setValueChangeMode(ValueChangeMode.LAZY);
        text.setValueChangeTimeout(AUTOSAVE_DELAY_MS);
        text.addValueChangeListener(e -> {
            if (!settingValue) {
                callbacks.textChanged(this, e.getValue());
            }
        });

        hidden.setText(Boolean.TRUE.equals(block.getContent().getLost()) ? lostLabel : hiddenLabel);
        reveal.setText(revealLabel);
        reveal.addClickListener(e -> callbacks.reveal(this));
        lock.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        lock.addClickListener(e -> callbacks.toggleLock(this));

        Button up = new Button(VaadinIcon.ARROW_UP.create(), e -> callbacks.move(this, -1));
        Button down = new Button(VaadinIcon.ARROW_DOWN.create(), e -> callbacks.move(this, 1));
        delete = new Button(VaadinIcon.TRASH.create(), e -> callbacks.remove(this));
        for (Button b : new Button[]{up, down, delete}) {
            b.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        }

        setWidthFull();
        setDefaultVerticalComponentAlignment(FlexComponent.Alignment.START);
        add(text, hidden, reveal, lock, up, down, delete);
        setFlexGrow(1, text, hidden);
        assignIds();
        refresh();
    }

    public Block getBlock() {
        return block;
    }

    public boolean isRevealed() {
        return revealed;
    }

    public String getText() {
        return text.getValue();
    }

    /** Shows the decrypted text of a locked block. */
    public void showRevealed(final String plain) {
        revealed = true;
        setText(plain);
        refresh();
    }

    private void assignIds() {
        int p = block.getPosition();
        text.setId("block-" + p + "-text");
        hidden.setId("block-" + p + "-hidden");
        reveal.setId("block-" + p + "-reveal");
        lock.setId("block-" + p + "-lock");
        delete.setId("block-" + p + "-delete");
    }

    private void refresh() {
        SecretText content = block.getContent();
        boolean locked = Boolean.TRUE.equals(content.getLocked());
        boolean lost = Boolean.TRUE.equals(content.getLost());
        boolean showText = !lost && (!locked || revealed);
        if (!locked) {
            setText(content.getPlain());
        }
        text.setVisible(showText);
        hidden.setVisible(!showText);
        reveal.setVisible(locked && !revealed && !lost);
        lock.setIcon(locked ? VaadinIcon.LOCK.create() : VaadinIcon.UNLOCK.create());
        lock.setEnabled(!lost);
    }

    private void setText(final String value) {
        settingValue = true;
        try {
            text.setValue(value == null ? "" : value);
        } finally {
            settingValue = false;
        }
    }
}
