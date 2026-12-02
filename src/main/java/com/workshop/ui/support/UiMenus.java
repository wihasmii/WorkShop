package com.workshop.ui.support;

import javafx.scene.control.MenuItem;

/** Small helpers for building right-click menus. */
public final class UiMenus {

    private UiMenus() {}

    public static MenuItem item(String text, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(e -> action.run());
        return item;
    }

    public static MenuItem item(String text, boolean disabled, Runnable action) {
        MenuItem item = item(text, action);
        item.setDisable(disabled);
        return item;
    }
}
