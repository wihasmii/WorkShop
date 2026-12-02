package com.workshop.ui.support;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.stage.Stage;

/** Shared UI helpers for tab controllers. */
public final class UiSupport {

    private UiSupport() {}

    public static void showError(Stage stage, String message, Throwable t) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.initOwner(stage);
        a.setHeaderText(message);
        a.setContentText(t != null ? t.getMessage() : "");
        a.showAndWait();
    }

    public static Stage stage(Node node) {
        return (Stage) node.getScene().getWindow();
    }

    public static Label emptyStateLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("empty-state");
        label.setWrapText(true);
        label.setMaxWidth(360);
        label.setAlignment(Pos.CENTER);
        return label;
    }
}
