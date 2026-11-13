package com.nexus.ui.dialog;

import com.nexus.model.RecurringSlot;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;

public final class SlotFormDialog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private SlotFormDialog() {}

    public static Optional<RecurringSlot> show(Window owner, RecurringSlot existing) {
        Dialog<RecurringSlot> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(existing == null ? "New weekly slot" : "Edit weekly slot");

        TextField titleField = new TextField();
        ComboBox<DayOfWeek> dayCombo = new ComboBox<>(FXCollections.observableArrayList(DayOfWeek.values()));
        dayCombo.setValue(DayOfWeek.MONDAY);
        TextField startField = new TextField();
        TextField endField = new TextField();
        CheckBox workBlock = new CheckBox("Work block");
        Label errorLabel = FormDialogSupport.createErrorLabel();

        if (existing != null) {
            titleField.setText(existing.getTitle());
            dayCombo.setValue(DayOfWeek.of(existing.getDayOfWeek()));
            startField.setText(TIME.format(existing.getStartTime()));
            endField.setText(TIME.format(existing.getEndTime()));
            workBlock.setSelected(existing.isWorkBlock());
        } else {
            startField.setPromptText("09:00");
            endField.setPromptText("10:00");
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(16));
        int r = 0;
        grid.addRow(r++, new Label("Title"), titleField);
        grid.addRow(r++, new Label("Day"), dayCombo);
        grid.addRow(r++, new Label("Start (HH:mm)"), startField);
        grid.addRow(r++, new Label("End (HH:mm)"), endField);
        grid.addRow(r++, workBlock, new Label());
        FormDialogSupport.addErrorRow(grid, r, errorLabel);
        dialog.getDialogPane().setContent(grid);

        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        FormDialogSupport.wireSaveValidation(
                dialog, saveType, errorLabel, () -> validate(titleField, dayCombo, startField, endField));

        dialog.setResultConverter(
                btn -> {
                    if (btn != saveType) {
                        return null;
                    }
                    return buildSlot(existing, titleField, dayCombo, startField, endField, workBlock);
                });

        return dialog.showAndWait().filter(s -> s != null);
    }

    private static String validate(
            TextField titleField, ComboBox<DayOfWeek> dayCombo, TextField startField, TextField endField) {
        if (titleField.getText() == null || titleField.getText().isBlank()) {
            return "Title is required.";
        }
        if (dayCombo.getValue() == null) {
            return "Day of week is required.";
        }
        LocalTime start = parseTime(startField.getText());
        if (start == null) {
            return "Start time must be HH:mm (e.g. 09:00).";
        }
        LocalTime end = parseTime(endField.getText());
        if (end == null) {
            return "End time must be HH:mm (e.g. 10:00).";
        }
        if (!end.isAfter(start)) {
            return "End time must be after start time.";
        }
        return null;
    }

    private static RecurringSlot buildSlot(
            RecurringSlot existing,
            TextField titleField,
            ComboBox<DayOfWeek> dayCombo,
            TextField startField,
            TextField endField,
            CheckBox workBlock) {
        String title = titleField.getText().strip();
        int dow = dayCombo.getValue().getValue();
        LocalTime start = parseTime(startField.getText().strip());
        LocalTime end = parseTime(endField.getText().strip());
        String id = existing != null ? existing.getId() : UUID.randomUUID().toString();
        return new RecurringSlot(id, title, dow, start, end, workBlock.isSelected());
    }

    private static LocalTime parseTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(raw.strip(), TIME);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
