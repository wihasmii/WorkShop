package com.workshop.ui.dialog;

import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

import java.util.function.Supplier;

/** Shared validation and confirmation helpers for modal forms. */
public final class FormDialogSupport {

    private FormDialogSupport() {}

    public static Label createErrorLabel() {
        Label label = new Label();
        label.getStyleClass().add("form-error");
        label.setWrapText(true);
        label.setMaxWidth(420);
        return label;
    }

    public static void addErrorRow(GridPane grid, int row, Label errorLabel) {
        GridPane.setColumnSpan(errorLabel, 2);
        grid.add(errorLabel, 0, row, 2, 1);
    }

    /** Blocks Save and shows {@code errorLabel} when {@code validate} returns a non-blank message. */
    public static void wireSaveValidation(
            Dialog<?> dialog, ButtonType saveType, Label errorLabel, Supplier<String> validate) {
        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
        saveButton.addEventFilter(
                ActionEvent.ACTION,
                ev -> {
                    String message = validate.get();
                    if (message != null && !message.isBlank()) {
                        errorLabel.setText(message);
                        ev.consume();
                    } else {
                        errorLabel.setText("");
                    }
                });
    }

    public static boolean confirmDelete(Window owner, String header, String details) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.initOwner(owner);
        alert.setTitle("Confirm delete");
        alert.setHeaderText(header);
        alert.setContentText(details != null ? details : "");
        return alert.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }
}
