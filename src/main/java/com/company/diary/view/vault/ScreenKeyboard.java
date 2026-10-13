package com.company.diary.view.vault;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * An on-screen keyboard for the secret password: keys are reshuffled after every press, so a keylogger gets
 * nothing and recorded click positions say nothing. A screen recorder still sees which keys were clicked.
 */
public class ScreenKeyboard extends VerticalLayout {

    private static final String RU = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    private static final String EN = "abcdefghijklmnopqrstuvwxyz";
    private static final String OTHER = "0123456789-_.,!?@#$%&*+=:;";

    private final TextField target;
    private final SecureRandom random = new SecureRandom();
    private final Div keys = new Div();
    private boolean russian;
    private boolean upper;

    public ScreenKeyboard(final TextField target, final Locale locale, final String shiftLabel,
                          final String layoutLabel, final String backspaceLabel) {
        this.target = target;
        this.russian = "ru".equals(locale.getLanguage());
        setId("vault-osk");
        setPadding(false);
        setSpacing(false);
        keys.getStyle().set("display", "grid").set("grid-template-columns", "repeat(12, 2.4em)")
                .set("gap", "2px");
        Button shift = new Button(shiftLabel, e -> {
            upper = !upper;
            shuffle();
        });
        shift.setId("vault-osk-shift");
        Button layout = new Button(layoutLabel, e -> {
            russian = !russian;
            shuffle();
        });
        layout.setId("vault-osk-layout");
        Button backspace = new Button(backspaceLabel, e -> {
            String v = target.getValue();
            if (!v.isEmpty()) {
                target.setValue(v.substring(0, v.length() - 1));
            }
            shuffle();
        });
        backspace.setId("vault-osk-backspace");
        Button space = new Button("␣", e -> {
            target.setValue(target.getValue() + " ");
            shuffle();
        });
        space.setId("vault-osk-space");
        add(keys, new HorizontalLayout(shift, layout, space, backspace));
        shuffle();
    }

    /** The key currently showing {@code ch}, for tests. */
    Button key(final char ch) {
        return keys.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getText().equals(String.valueOf(ch))).findFirst().orElseThrow();
    }

    private void shuffle() {
        keys.removeAll();
        String letters = russian ? RU : EN;
        List<String> all = new ArrayList<>();
        for (char c : (letters + OTHER).toCharArray()) {
            all.add(String.valueOf(upper ? Character.toUpperCase(c) : c));
        }
        Collections.shuffle(all, random);
        for (String ch : all) {
            Button key = new Button(ch, e -> {
                target.setValue(target.getValue() + ch);
                shuffle();
            });
            key.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_CONTRAST);
            key.getStyle().set("min-width", "2.4em").set("padding", "0");
            keys.add(key);
        }
    }
}
