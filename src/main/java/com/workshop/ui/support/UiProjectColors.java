package com.workshop.ui.support;

import com.workshop.model.enums.ProjectColor;

import javafx.scene.layout.Region;

/** Thin bar drawn before a task or project title. */
public final class UiProjectColors {

    private UiProjectColors() {}

    public static Region bar(ProjectColor color) {
        Region bar = new Region();
        bar.getStyleClass().add("project-color-bar");
        bar.getStyleClass().add(color.styleClass());
        bar.setMouseTransparent(true);
        return bar;
    }
}
