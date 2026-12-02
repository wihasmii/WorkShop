package com.workshop.ui.dialog;

import com.workshop.model.CalendarEvent;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;

public final class EventFormDialog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private EventFormDialog() {}

    public static Optional<CalendarEvent> show(Window owner, CalendarEvent existing) {
        return show(owner, existing, null);
    }

    /**
     * @param conflictDescription optional multi-line schedule conflict text shown when editing
     */
    public static Optional<CalendarEvent> show(
            Window owner, CalendarEvent existing, String conflictDescription) {
        Dialog<CalendarEvent> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(existing == null ? "New event" : "Edit event");

        TextField titleField = new TextField();
        DatePicker datePicker = new DatePicker();
        TextField startField = new TextField();
        TextField endField = new TextField();
        TextArea notesArea = new TextArea();
        notesArea.setPrefRowCount(3);
        Label errorLabel = FormDialogSupport.createErrorLabel();
        Label conflictLabel = new Label();
        conflictLabel.getStyleClass().add("conflict-banner");
        conflictLabel.setWrapText(true);
        conflictLabel.setMaxWidth(420);
        boolean showConflict =
                conflictDescription != null && !conflictDescription.isBlank();
        if (showConflict) {
            conflictLabel.setText("Schedule conflict:\n" + conflictDescription.strip());
        }
        conflictLabel.setVisible(showConflict);
        conflictLabel.setManaged(showConflict);

        if (existing != null) {
            titleField.setText(existing.getTitle());
            datePicker.setValue(existing.getEventDate());
            startField.setText(TIME.format(existing.getStartTime()));
            endField.setText(TIME.format(existing.getEndTime()));
            existing.getNotes().ifPresent(notesArea::setText);
        } else {
            datePicker.setValue(LocalDate.now());
            startField.setPromptText("09:00");
            endField.setPromptText("10:00");
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(16));
        int r = 0;
        if (showConflict) {
            grid.add(conflictLabel, 0, r++, 2, 1);
        }
        grid.addRow(r++, new Label("Title"), titleField);
        grid.addRow(r++, new Label("Date"), datePicker);
        grid.addRow(r++, new Label("Start (HH:mm)"), startField);
        grid.addRow(r++, new Label("End (HH:mm)"), endField);
        grid.addRow(r++, new Label("Notes"), notesArea);
        FormDialogSupport.addErrorRow(grid, r, errorLabel);
        dialog.getDialogPane().setContent(grid);

        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        FormDialogSupport.wireSaveValidation(dialog, saveType, errorLabel, () -> validate(titleField, datePicker, startField, endField));

        dialog.setResultConverter(
                btn -> {
                    if (btn != saveType) {
                        return null;
                    }
                    return buildEvent(existing, titleField, datePicker, startField, endField, notesArea);
                });

        return dialog.showAndWait().filter(e -> e != null);
    }

    private static String validate(
            TextField titleField, DatePicker datePicker, TextField startField, TextField endField) {
        if (titleField.getText() == null || titleField.getText().isBlank()) {
            return "Title is required.";
        }
        if (datePicker.getValue() == null) {
            return "Date is required.";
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

    private static CalendarEvent buildEvent(
            CalendarEvent existing,
            TextField titleField,
            DatePicker datePicker,
            TextField startField,
            TextField endField,
            TextArea notesArea) {
        String title = titleField.getText().strip();
        LocalDate d = datePicker.getValue();
        LocalTime start = parseTime(startField.getText().strip());
        LocalTime end = parseTime(endField.getText().strip());
        String notes = notesArea.getText();
        String id = existing != null ? existing.getId() : UUID.randomUUID().toString();
        return new CalendarEvent(id, title, d, start, end, notes.isBlank() ? null : notes);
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
