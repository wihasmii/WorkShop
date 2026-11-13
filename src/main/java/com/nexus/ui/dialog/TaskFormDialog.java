package com.nexus.ui.dialog;

import com.nexus.model.CalendarEvent;
import com.nexus.model.Project;
import com.nexus.model.Task;
import com.nexus.model.enums.Horizon;
import com.nexus.model.enums.Priority;
import com.nexus.model.enums.TaskStatus;
import com.nexus.service.ProjectTimeline;
import com.nexus.service.WeeklyScheduleRrule;
import com.nexus.ui.support.UiIcons;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class TaskFormDialog {

    private TaskFormDialog() {}

    public static Optional<Task> show(Window owner, Task existing, List<CalendarEvent> events) {
        return show(owner, existing, events, List.of());
    }

    public static Optional<Task> show(
            Window owner, Task existing, List<CalendarEvent> events, List<Project> projects) {
        return show(owner, existing, events, projects, null);
    }

    /**
     * @param presetProjectId when creating a task, pre-select this project (backlog or event-anchored only)
     */
    public static Optional<Task> show(
            Window owner,
            Task existing,
            List<CalendarEvent> events,
            List<Project> projects,
            String presetProjectId) {
        Dialog<Task> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(existing == null ? "New task" : "Edit task");

        Map<String, CalendarEvent> eventMap =
                events.stream().collect(Collectors.toMap(CalendarEvent::getId, e -> e));

        TextField titleField = new TextField();
        TextArea notesArea = new TextArea();
        notesArea.setPrefRowCount(3);
        notesArea.setWrapText(true);
        notesArea.setPromptText("Optional notes");
        ComboBox<Horizon> horizonCombo = new ComboBox<>();
        ComboBox<Priority> priorityCombo = new ComboBox<>(FXCollections.observableArrayList(Priority.values()));
        ComboBox<Project> projectCombo = new ComboBox<>();
        projectCombo.getItems().add(null);
        projectCombo.getItems().addAll(projects);
        projectCombo.setButtonCell(projectComboCell());
        projectCombo.setCellFactory(lv -> projectComboCell());
        horizonCombo.setCellFactory(lv -> horizonComboCell());
        horizonCombo.setButtonCell(horizonComboCell());
        priorityCombo.setCellFactory(lv -> priorityComboCell());
        priorityCombo.setButtonCell(priorityComboCell());

        EnumMap<DayOfWeek, CheckBox> weekdayBoxes = new EnumMap<>(DayOfWeek.class);
        HBox weekdayBox = new HBox(8);
        for (DayOfWeek dow : WeeklyScheduleRrule.weekOrder()) {
            CheckBox cb =
                    new CheckBox(dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()));
            weekdayBoxes.put(dow, cb);
            weekdayBox.getChildren().add(cb);
        }
        Label weekdaysLabel = formLabel("Weekdays");

        ComboBox<CalendarEvent> anchorCombo = new ComboBox<>();
        anchorCombo.setItems(FXCollections.observableArrayList(events));
        anchorCombo.setCellFactory(
                lv ->
                        new javafx.scene.control.ListCell<>() {
                            @Override
                            protected void updateItem(CalendarEvent item, boolean empty) {
                                super.updateItem(item, empty);
                                setText(empty || item == null ? null : formatEvent(item));
                            }
                        });
        anchorCombo.setButtonCell(
                new javafx.scene.control.ListCell<>() {
                    @Override
                    protected void updateItem(CalendarEvent item, boolean empty) {
                        super.updateItem(item, empty);
                        setText(empty || item == null ? null : formatEvent(item));
                    }
                });
        Spinner<Integer> offsetSpinner =
                new Spinner<>(
                        new SpinnerValueFactory.IntegerSpinnerValueFactory(
                                ProjectTimeline.MIN_OFFSET_DAYS,
                                ProjectTimeline.MAX_OFFSET_DAYS,
                                0));
        DatePicker deadlinePicker = new DatePicker();
        CheckBox anchorCheck = new CheckBox("Anchor to event");
        Label deadlinePreview = new Label("—");
        Label horizonHint = new Label();
        horizonHint.getStyleClass().add("section-label");
        Label errorLabel = FormDialogSupport.createErrorLabel();

        Label deadlineDateLabel = formLabel("Deadline");
        Label anchorLabel = formLabel("Anchor event");
        Label offsetLabel = formLabel("Offset days");
        Label deadlineLabel = formLabel("Effective deadline");
        boolean[] offsetSeeded = {false};

        if (existing != null) {
            titleField.setText(existing.getTitle());
            existing.getNotes().ifPresent(notesArea::setText);
            horizonCombo.setValue(existing.getHorizon());
            priorityCombo.setValue(existing.getPriority());
            existing.getProjectId()
                    .flatMap(pid -> projects.stream().filter(p -> p.getId().equals(pid)).findFirst())
                    .ifPresent(projectCombo::setValue);
            Set<DayOfWeek> selected = WeeklyScheduleRrule.parseWeekdays(existing.getRrule().orElse(null));
            for (DayOfWeek d : selected) {
                CheckBox cb = weekdayBoxes.get(d);
                if (cb != null) {
                    cb.setSelected(true);
                }
            }
            existing.getAnchorEventId()
                    .flatMap(aid -> Optional.ofNullable(eventMap.get(aid)))
                    .ifPresent(anchorCombo::setValue);
            existing.getAnchorOffsetDays().ifPresent(o -> offsetSpinner.getValueFactory().setValue(o));
            existing.getDeadline().ifPresent(deadlinePicker::setValue);
            if (existing.getAnchorEventId().isPresent()) {
                anchorCheck.setSelected(true);
                offsetSeeded[0] = true;
            }
        } else {
            horizonCombo.setValue(Horizon.DAILY);
            priorityCombo.setValue(Priority.MEDIUM);
            if (presetProjectId != null) {
                projects.stream()
                        .filter(p -> p.getId().equals(presetProjectId))
                        .findFirst()
                        .ifPresent(projectCombo::setValue);
            }
        }

        Runnable updatePreview =
                () -> {
                    CalendarEvent ev = anchorCombo.getValue();
                    if (ev == null) {
                        deadlinePreview.setText("—");
                    } else {
                        int off = offsetSpinner.getValue() != null ? offsetSpinner.getValue() : 0;
                        deadlinePreview.setText(ev.getEventDate().plusDays(off).toString());
                    }
                };
        Runnable seedOffset =
                () -> {
                    if (offsetSeeded[0] || !anchorCheck.isSelected()) {
                        return;
                    }
                    LocalDate date = deadlinePicker.getValue();
                    CalendarEvent event = anchorCombo.getValue();
                    if (date == null || event == null) {
                        return;
                    }
                    offsetSpinner
                            .getValueFactory()
                            .setValue(ProjectTimeline.offsetDays(event.getEventDate(), date));
                    offsetSeeded[0] = true;
                };
        anchorCombo.valueProperty().addListener((o, a, b) -> {
            seedOffset.run();
            updatePreview.run();
        });
        offsetSpinner.valueProperty().addListener((o, a, b) -> updatePreview.run());
        updatePreview.run();

        boolean[] syncingHorizon = {false};
        Runnable syncHorizonUi =
                () -> {
                    if (syncingHorizon[0]) {
                        return;
                    }
                    syncingHorizon[0] = true;
                    try {
                    boolean inProject = projectCombo.getValue() != null;
                    List<Horizon> allowed =
                            inProject
                                    ? List.of(Horizon.BACKLOG, Horizon.EVENT_ANCHORED)
                                    : List.of(Horizon.values());
                    Horizon current = horizonCombo.getValue();
                    horizonCombo.setItems(FXCollections.observableArrayList(allowed));
                    if (current != null && allowed.contains(current)) {
                        horizonCombo.setValue(current);
                    } else {
                        horizonCombo.setValue(inProject ? Horizon.BACKLOG : Horizon.DAILY);
                    }

                    Horizon h = horizonCombo.getValue();
                    boolean schedule = h == Horizon.WEEKLY_SCHEDULE;
                    boolean deadlineHorizon = h == Horizon.EVENT_ANCHORED;
                    boolean linked = deadlineHorizon && anchorCheck.isSelected();

                    weekdaysLabel.setVisible(schedule);
                    weekdaysLabel.setManaged(schedule);
                    weekdayBox.setVisible(schedule);
                    weekdayBox.setManaged(schedule);

                    deadlineDateLabel.setVisible(deadlineHorizon && !linked);
                    deadlineDateLabel.setManaged(deadlineHorizon && !linked);
                    deadlinePicker.setVisible(deadlineHorizon && !linked);
                    deadlinePicker.setManaged(deadlineHorizon && !linked);
                    anchorCheck.setVisible(deadlineHorizon);
                    anchorCheck.setManaged(deadlineHorizon);

                    anchorLabel.setVisible(linked);
                    anchorLabel.setManaged(linked);
                    anchorCombo.setVisible(linked);
                    anchorCombo.setManaged(linked);
                    offsetLabel.setVisible(linked);
                    offsetLabel.setManaged(linked);
                    offsetSpinner.setVisible(linked);
                    offsetSpinner.setManaged(linked);
                    deadlineLabel.setVisible(linked);
                    deadlineLabel.setManaged(linked);
                    deadlinePreview.setVisible(linked);
                    deadlinePreview.setManaged(linked);

                    horizonHint.setText(
                            switch (h) {
                                case BACKLOG -> "General backlog — no calendar due date";
                                case DAILY -> "Appears every day until completed for that day";
                                case WEEKLY_BACKLOG -> "Due any day this ISO week until completed";
                                case WEEKLY_SCHEDULE -> "Appears on selected weekdays until completed that week";
                                case EVENT_ANCHORED ->
                                        "Due on a date. Anchor to an event and the date follows that event.";
                                case null -> "";
                            });

                    if (!deadlineHorizon) {
                        anchorCheck.setSelected(false);
                        anchorCombo.setValue(null);
                        deadlinePicker.setValue(null);
                        offsetSeeded[0] = false;
                        offsetSpinner.getValueFactory().setValue(0);
                    } else if (linked && events.isEmpty()) {
                        deadlinePreview.setText("— (add an event on the Schedule tab first)");
                    } else if (linked) {
                        updatePreview.run();
                    }
                    } finally {
                        syncingHorizon[0] = false;
                    }
                };
        // Clear weekdays only when leaving WEEKLY_SCHEDULE (not on first sync / edit load).
        horizonCombo
                .valueProperty()
                .addListener(
                        (o, oldH, newH) -> {
                            if (oldH == Horizon.WEEKLY_SCHEDULE && newH != Horizon.WEEKLY_SCHEDULE) {
                                weekdayBoxes.values().forEach(cb -> cb.setSelected(false));
                            }
                            syncHorizonUi.run();
                        });
        projectCombo.valueProperty().addListener((o, a, b) -> syncHorizonUi.run());
        anchorCheck
                .selectedProperty()
                .addListener(
                        (o, was, selected) -> {
                            if (syncingHorizon[0]) {
                                return;
                            }
                            if (selected) {
                                seedOffset.run();
                            } else {
                                CalendarEvent event = anchorCombo.getValue();
                                if (event != null) {
                                    int off = offsetSpinner.getValue() != null ? offsetSpinner.getValue() : 0;
                                    deadlinePicker.setValue(event.getEventDate().plusDays(off));
                                }
                                anchorCombo.setValue(null);
                                offsetSeeded[0] = false;
                            }
                            syncHorizonUi.run();
                        });
        syncHorizonUi.run();

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(16));
        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(Region.USE_PREF_SIZE);
        labelCol.setHgrow(javafx.scene.layout.Priority.NEVER);
        ColumnConstraints fieldCol = new ColumnConstraints();
        fieldCol.setHgrow(javafx.scene.layout.Priority.ALWAYS);
        fieldCol.setFillWidth(true);
        grid.getColumnConstraints().addAll(labelCol, fieldCol);

        int r = 0;
        grid.addRow(r++, formLabel("Title"), titleField);
        grid.addRow(r++, formLabel("Notes"), notesArea);
        grid.addRow(r++, formLabel("Project"), projectCombo);
        grid.addRow(r++, formLabel("Horizon"), horizonCombo);
        grid.add(horizonHint, 1, r++);
        grid.addRow(r++, formLabel("Priority"), priorityCombo);
        grid.addRow(r++, weekdaysLabel, weekdayBox);
        grid.addRow(r++, deadlineDateLabel, deadlinePicker);
        grid.addRow(r++, formLabel(""), anchorCheck);
        grid.addRow(r++, anchorLabel, anchorCombo);
        grid.addRow(r++, offsetLabel, offsetSpinner);
        grid.addRow(r++, deadlineLabel, deadlinePreview);
        FormDialogSupport.addErrorRow(grid, r, errorLabel);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setPrefWidth(560);
        dialog.getDialogPane().setMinWidth(480);

        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        FormDialogSupport.wireSaveValidation(
                dialog,
                saveType,
                errorLabel,
                () ->
                        validate(
                                titleField,
                                horizonCombo,
                                priorityCombo,
                                anchorCheck,
                                deadlinePicker,
                                anchorCombo,
                                events,
                                weekdayBoxes));

        dialog.setResultConverter(
                btn -> {
                    if (btn != saveType) {
                        return null;
                    }
                    return buildTask(
                            existing,
                            titleField,
                            notesArea,
                            projectCombo,
                            horizonCombo,
                            priorityCombo,
                            weekdayBoxes,
                            anchorCheck,
                            deadlinePicker,
                            anchorCombo,
                            offsetSpinner);
                });

        return dialog.showAndWait().filter(t -> t != null);
    }

    private static String validate(
            TextField titleField,
            ComboBox<Horizon> horizonCombo,
            ComboBox<Priority> priorityCombo,
            CheckBox anchorCheck,
            DatePicker deadlinePicker,
            ComboBox<CalendarEvent> anchorCombo,
            List<CalendarEvent> events,
            EnumMap<DayOfWeek, CheckBox> weekdayBoxes) {
        if (titleField.getText() == null || titleField.getText().isBlank()) {
            return "Title is required.";
        }
        if (horizonCombo.getValue() == null) {
            return "Horizon is required.";
        }
        if (priorityCombo.getValue() == null) {
            return "Priority is required.";
        }
        Horizon h = horizonCombo.getValue();
        if (h == Horizon.WEEKLY_SCHEDULE && selectedWeekdays(weekdayBoxes).isEmpty()) {
            return "Select at least one weekday for weekly schedule.";
        }
        if (h == Horizon.EVENT_ANCHORED) {
            if (anchorCheck.isSelected()) {
                if (events.isEmpty()) {
                    return "Create an event on the Schedule tab before anchoring a deadline.";
                }
                if (anchorCombo.getValue() == null) {
                    return "Anchored deadlines require an event.";
                }
            } else if (deadlinePicker.getValue() == null) {
                return "A deadline date is required.";
            }
        }
        return null;
    }

    private static Task buildTask(
            Task existing,
            TextField titleField,
            TextArea notesArea,
            ComboBox<Project> projectCombo,
            ComboBox<Horizon> horizonCombo,
            ComboBox<Priority> priorityCombo,
            EnumMap<DayOfWeek, CheckBox> weekdayBoxes,
            CheckBox anchorCheck,
            DatePicker deadlinePicker,
            ComboBox<CalendarEvent> anchorCombo,
            Spinner<Integer> offsetSpinner) {
        String title = titleField.getText().strip();
        String notesText = notesArea.getText() != null ? notesArea.getText().strip() : "";
        String notes = notesText.isEmpty() ? null : notesText;
        Horizon h = horizonCombo.getValue();
        String rrule = null;
        if (h == Horizon.WEEKLY_SCHEDULE) {
            rrule = WeeklyScheduleRrule.format(selectedWeekdays(weekdayBoxes));
        }
        String anchorId = null;
        Integer off = null;
        LocalDate fixedDeadline = null;
        if (h == Horizon.EVENT_ANCHORED && anchorCheck.isSelected()) {
            anchorId = anchorCombo.getValue() != null ? anchorCombo.getValue().getId() : null;
            off = offsetSpinner.getValue();
        } else if (h == Horizon.EVENT_ANCHORED) {
            fixedDeadline = deadlinePicker.getValue();
        }
        String id = existing != null ? existing.getId() : UUID.randomUUID().toString();
        TaskStatus status = existing != null ? existing.getStatus() : TaskStatus.OPEN;
        Integer po = existing != null ? existing.getPriorityOrder().orElse(null) : null;
        java.time.LocalDate lastCompleted = existing != null ? existing.getLastCompleted().orElse(null) : null;
        LocalDateTime created = existing != null ? existing.getCreatedAt() : LocalDateTime.now();
        String asgSlot = existing != null ? existing.getAssignedSlotId().orElse(null) : null;
        java.time.LocalDate asgDate = existing != null ? existing.getAssignedDate().orElse(null) : null;
        String projectId = projectCombo.getValue() != null ? projectCombo.getValue().getId() : null;
        return new Task(
                id,
                title,
                status,
                h,
                priorityCombo.getValue(),
                po,
                rrule,
                lastCompleted,
                anchorId,
                off,
                asgSlot,
                asgDate,
                notes,
                projectId,
                fixedDeadline,
                created);
    }

    private static Set<DayOfWeek> selectedWeekdays(EnumMap<DayOfWeek, CheckBox> weekdayBoxes) {
        EnumSet<DayOfWeek> set = EnumSet.noneOf(DayOfWeek.class);
        for (Map.Entry<DayOfWeek, CheckBox> e : weekdayBoxes.entrySet()) {
            if (e.getValue().isSelected()) {
                set.add(e.getKey());
            }
        }
        return set;
    }

    private static String formatEvent(CalendarEvent e) {
        return e.getTitle() + " — " + e.getEventDate();
    }

    private static Label formLabel(String text) {
        Label label = new Label(text);
        label.setMinWidth(Region.USE_PREF_SIZE);
        label.setEllipsisString("");
        return label;
    }

    private static ListCell<Project> projectComboCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Project item, boolean empty) {
                super.updateItem(item, empty);
                setText(item == null ? "Miscellaneous" : item.getTitle());
            }
        };
    }

    private static ListCell<Horizon> horizonComboCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Horizon item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                setText(UiIcons.horizonLabel(item));
                setGraphic(UiIcons.horizonIcon(item));
            }
        };
    }

    private static ListCell<Priority> priorityComboCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Priority item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                setText(item.name());
                setGraphic(UiIcons.priorityIcon(item).orElse(null));
            }
        };
    }
}
