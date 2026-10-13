package com.company.diary.view.vault;

import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.util.UUID;

/**
 * A field for the secret password that browsers do not recognize as a password, so they do not offer to
 * save it: a plain text input, characters hidden by CSS ({@code -webkit-text-security}), no form, random
 * name, autocomplete off. Where the CSS property is not supported the input falls back to
 * {@code type=password}, so the password is never shown in clear.
 */
public final class SecretField {

    private SecretField() {
    }

    public static TextField create(final String label, final String id) {
        TextField field = new TextField(label);
        field.setId(id);
        field.addClassName("diary-secret");
        field.setValueChangeMode(ValueChangeMode.EAGER);
        field.setAutoselect(false);
        field.getElement().setAttribute("autocomplete", "off");
        field.getElement().setAttribute("autocorrect", "off");
        field.getElement().setAttribute("autocapitalize", "off");
        field.getElement().setAttribute("spellcheck", "false");
        field.getElement().setAttribute("name", "f" + UUID.randomUUID().toString().replace("-", ""));
        // password managers that ignore autocomplete=off still skip fields marked this way
        field.getElement().setAttribute("data-lpignore", "true");
        field.getElement().setAttribute("data-1p-ignore", "true");
        field.getElement().setAttribute("data-bwignore", "true");
        field.getElement().executeJs("""
                const input = $0.querySelector('input');
                if (input) {
                  input.setAttribute('autocomplete', 'off');
                  input.setAttribute('spellcheck', 'false');
                  if (!CSS.supports('-webkit-text-security', 'disc')) { input.type = 'password'; }
                }""", field.getElement());
        return field;
    }
}
