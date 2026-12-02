package com.workshop.ui.dialog;

import com.workshop.model.RecurringSlot;
import com.workshop.model.SlotGroup;
import com.workshop.model.enums.ProjectColor;
import com.workshop.service.ScheduleService;
import com.workshop.ui.support.UiProjectColors;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class SlotFormDialog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public record SlotSave(
            String title,
            List<DayOfWeek> days,
            LocalTime start,
            LocalTime end,
            boolean workBlock,
            String groupId,
            String newGroupName,
            ProjectColor newGroupColor) {}

    private SlotFormDialog() {}

    public static Optional<SlotSave> show(
            Window owner, RecurringSlot existing, ScheduleService scheduleService) {
        Dialog<SlotSave> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(existing == null ? "New weekly slot" : "Edit weekly slot");

        TextField titleField = new TextField();
        TextField startField = new TextField();
        TextField endField = new TextField();
        CheckBox workBlock = new CheckBox("Work block");
        Label errorLabel = FormDialogSupport.createErrorLabel();

        EnumMap<DayOfWeek, CheckBox> dayChecks = new EnumMap<>(DayOfWeek.class);
        FlowPane daysPane = new FlowPane(8, 6);
        for (DayOfWeek day : DayOfWeek.values()) {
            CheckBox box = new CheckBox(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()));
            dayChecks.put(day, box);
            daysPane.getChildren().add(box);
        }
        ComboBox<DayOfWeek> dayCombo =
                new ComboBox<>(FXCollections.observableArrayList(DayOfWeek.values()));
        dayCombo.setValue(DayOfWeek.MONDAY);

        List<SlotGroup> groups = scheduleService.listSlotGroups();
        ComboBox<SlotGroup> groupCombo = new ComboBox<>();
        groupCombo.getItems().add(null);
        groupCombo.getItems().addAll(groups);
        groupCombo.setCellFactory(lv -> groupCell());
        groupCombo.setButtonCell(groupCell());
        CheckBox createGroup = new CheckBox("Create new group");
        TextField newGroupName = new TextField();
        newGroupName.setPromptText("Group name (e.g. School)");
        ComboBox<ProjectColor> colorCombo = new ComboBox<>();
        colorCombo.getItems().setAll(ProjectColor.values());
        colorCombo.setValue(ProjectColor.TEAL);
        colorCombo.setCellFactory(lv -> colorCell());
        colorCombo.setButtonCell(colorCell());
        HBox newGroupRow = new HBox(8, newGroupName, colorCombo);
        newGroupName.disableProperty().bind(createGroup.selectedProperty().not());
        colorCombo.disableProperty().bind(createGroup.selectedProperty().not());
        groupCombo.disableProperty().bind(createGroup.selectedProperty());

        if (existing != null) {
            titleField.setText(existing.getTitle());
            dayCombo.setValue(DayOfWeek.of(existing.getDayOfWeek()));
            startField.setText(TIME.format(existing.getStartTime()));
            endField.setText(TIME.format(existing.getEndTime()));
            workBlock.setSelected(existing.isWorkBlock());
            existing
                    .getGroupId()
                    .flatMap(
                            id ->
                                    groups.stream()
                                            .filter(g -> g.getId().equals(id))
                                            .findFirst())
                    .ifPresent(groupCombo::setValue);
        } else {
            startField.setPromptText("09:00");
            endField.setPromptText("10:00");
            dayChecks.get(DayOfWeek.MONDAY).setSelected(true);
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(16));
        int r = 0;
        grid.addRow(r++, new Label("Title"), titleField);
        if (existing == null) {
            grid.addRow(r++, new Label("Days"), daysPane);
        } else {
            grid.addRow(r++, new Label("Day"), dayCombo);
        }
        grid.addRow(r++, new Label("Start (HH:mm)"), startField);
        grid.addRow(r++, new Label("End (HH:mm)"), endField);
        grid.addRow(r++, workBlock, new Label());
        grid.addRow(r++, new Label("Group"), groupCombo);
        grid.addRow(r++, createGroup, newGroupRow);
        FormDialogSupport.addErrorRow(grid, r, errorLabel);
        dialog.getDialogPane().setContent(grid);

        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        FormDialogSupport.wireSaveValidation(
                dialog,
                saveType,
                errorLabel,
                () ->
                        validate(
                                titleField,
                                existing,
                                dayChecks,
                                dayCombo,
                                startField,
                                endField,
                                createGroup,
                                newGroupName));

        dialog.setResultConverter(
                btn -> {
                    if (btn != saveType) {
                        return null;
                    }
                    List<DayOfWeek> days = new ArrayList<>();
                    if (existing == null) {
                        for (var e : dayChecks.entrySet()) {
                            if (e.getValue().isSelected()) {
                                days.add(e.getKey());
                            }
                        }
                    } else {
                        days.add(dayCombo.getValue());
                    }
                    String groupId = null;
                    String newName = null;
                    ProjectColor newColor = null;
                    if (createGroup.isSelected()) {
                        newName = newGroupName.getText();
                        newColor = colorCombo.getValue();
                    } else if (groupCombo.getValue() != null) {
                        groupId = groupCombo.getValue().getId();
                    }
                    return new SlotSave(
                            titleField.getText().strip(),
                            days,
                            parseTime(startField.getText().strip()),
                            parseTime(endField.getText().strip()),
                            workBlock.isSelected(),
                            groupId,
                            newName,
                            newColor);
                });

        return dialog.showAndWait().filter(s -> s != null);
    }

    private static String validate(
            TextField titleField,
            RecurringSlot existing,
            EnumMap<DayOfWeek, CheckBox> dayChecks,
            ComboBox<DayOfWeek> dayCombo,
            TextField startField,
            TextField endField,
            CheckBox createGroup,
            TextField newGroupName) {
        if (titleField.getText() == null || titleField.getText().isBlank()) {
            return "Title is required.";
        }
        if (existing == null) {
            boolean any = dayChecks.values().stream().anyMatch(CheckBox::isSelected);
            if (!any) {
                return "Select at least one day.";
            }
        } else if (dayCombo.getValue() == null) {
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
        if (createGroup.isSelected()
                && (newGroupName.getText() == null || newGroupName.getText().isBlank())) {
            return "New group name is required.";
        }
        return null;
    }

    private static LocalTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(text.strip(), TIME);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static ListCell<SlotGroup> groupCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(SlotGroup item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                    setGraphic(null);
                } else if (item == null) {
                    setText("No group");
                    setGraphic(null);
                } else {
                    setText(item.getName());
                    setGraphic(UiProjectColors.bar(item.getColor()));
                }
            }
        };
    }

    private static ListCell<ProjectColor> colorCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(ProjectColor item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                setText(item.label());
                setGraphic(UiProjectColors.bar(item));
            }
        };
    }

    /** Apply a saved form to the schedule (create multi-day or update one slot). */
    public static void apply(ScheduleService scheduleService, RecurringSlot existing, SlotSave save) {
        String groupId = save.groupId();
        if (save.newGroupName() != null && !save.newGroupName().isBlank()) {
            groupId =
                    scheduleService
                            .createSlotGroup(save.newGroupName(), save.newGroupColor())
                            .getId();
        }
        if (existing == null) {
            scheduleService.createSlots(
                    save.title(), save.days(), save.start(), save.end(), save.workBlock(), groupId);
        } else {
            existing.setTitle(save.title());
            existing.setDayOfWeek(save.days().get(0).getValue());
            existing.setStartTime(save.start());
            existing.setEndTime(save.end());
            existing.setWorkBlock(save.workBlock());
            existing.setGroupId(groupId);
            scheduleService.updateSlot(existing);
        }
    }
}
