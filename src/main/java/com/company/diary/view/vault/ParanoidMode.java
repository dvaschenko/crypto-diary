package com.company.diary.view.vault;

import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;

/**
 * Whether "full paranoid" mode is on in this browser. The setting lives in localStorage; the main view
 * reads it once per page and keeps the answer on the UI.
 */
public final class ParanoidMode {

    private static final String KEY = "diary.paranoid";

    private ParanoidMode() {
    }

    public static boolean isOn() {
        UI ui = UI.getCurrent();
        return ui != null && Boolean.TRUE.equals(ComponentUtil.getData(ui, KEY));
    }

    public static void set(final UI ui, final boolean on) {
        ComponentUtil.setData(ui, KEY, on);
    }
}
