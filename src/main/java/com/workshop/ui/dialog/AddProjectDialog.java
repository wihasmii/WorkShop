package com.workshop.ui.dialog;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

import java.util.Optional;

/** Title-only prompt for a new root project. Timing and notes live on the detail window. */
public final class AddProjectDialog {

    private AddProjectDialog() {}

    public static Optional<String> show(Window owner) {
        Dialog<String> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle("Add project");
        dialog.setHeaderText("New project");
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        TextField title = new TextField();
        title.setPromptText("Title");
        title.setPrefColumnCount(24);

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.add(new Label("Title"), 0, 0);
        grid.add(title, 1, 0);
        Label error = FormDialogSupport.createErrorLabel();
        FormDialogSupport.addErrorRow(grid, 1, error);
        dialog.getDialogPane().setContent(grid);
        FormDialogSupport.wireSaveValidation(
                dialog,
                save,
                error,
                () -> title.getText() == null || title.getText().isBlank() ? "Title is required" : "");
        dialog.setResultConverter(button -> button == save ? title.getText().strip() : null);
        return dialog.showAndWait();
    }
}
