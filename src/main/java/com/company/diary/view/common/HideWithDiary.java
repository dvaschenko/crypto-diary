package com.company.diary.view.common;

import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dialog.Dialog;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Dialogs are not views and get no vault events; the ones that may show diary content register here and
 * the main view closes them on "Hide all".
 */
public final class HideWithDiary {

    private HideWithDiary() {
    }

    @SuppressWarnings("unchecked")
    private static Set<Dialog> dialogs(final UI ui) {
        Set<Dialog> set = (Set<Dialog>) ComponentUtil.getData(ui, HideWithDiary.class.getName());
        if (set == null) {
            set = new LinkedHashSet<>();
            ComponentUtil.setData(ui, HideWithDiary.class.getName(), set);
        }
        return set;
    }

    public static Dialog register(final Dialog dialog) {
        UI ui = UI.getCurrent();
        if (ui != null) {
            Set<Dialog> set = dialogs(ui);
            set.add(dialog);
            dialog.addOpenedChangeListener(e -> {
                if (!e.isOpened()) {
                    set.remove(dialog);
                }
            });
        }
        return dialog;
    }

    public static void closeAll(final UI ui) {
        new LinkedHashSet<>(dialogs(ui)).forEach(Dialog::close);
        dialogs(ui).clear();
    }
}
