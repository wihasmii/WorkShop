package com.workshop.ui.dialog;

import com.workshop.model.CalendarEvent;
import com.workshop.model.EffectiveDeadline;
import com.workshop.model.Project;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import com.workshop.service.ProjectService;
import com.workshop.service.ProjectTimeline;
import com.workshop.service.WeeklyScheduleRrule;
import com.workshop.ui.support.UiIcons;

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
        return show(owner, existing, events, projects, null, null);
    }

    public static Optional<Task> show(
            Window owner,
            Task existing,
            List<CalendarEvent> events,
            List<Project> projects,
            String presetProjectId) {
        return show(owner, existing, events, projects, presetProjectId, null);
    }

    /**
     * @param presetProjectId when creating a task, pre-select this project (backlog or event-anchored only)
     * @param projectService optional; enables anchoring to a parent project deadline
     */
    public static Optional<Task> show(
            Window owner,
            Task existing,
            List<CalendarEvent> events,
            List<Project> projects,
            String presetProjectId,
            ProjectService projectService) {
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

        ComboBox<AnchorChoice> anchorCombo = new ComboBox<>();
        anchorCombo.setMaxWidth(Double.MAX_VALUE);
        anchorCombo.setCellFactory(lv -> anchorChoiceCell());
        anchorCombo.setButtonCell(anchorChoiceCell());
        Spinner<Integer> offsetSpinner =
                new Spinner<>(
                        new SpinnerValueFactory.IntegerSpinnerValueFactory(
                                ProjectTimeline.MIN_OFFSET_DAYS,
                                ProjectTimeline.MAX_OFFSET_DAYS,
                                0));
        offsetSpinner.setVisible(false);
        offsetSpinner.setManaged(false);
        DatePicker deadlinePicker = new DatePicker();
        CheckBox anchorCheck = new CheckBox("Anchored");
        Label offsetText = new Label();
        offsetText.setWrapText(true);
        Label horizonHint = new Label();
        horizonHint.getStyleClass().add("section-label");
        Label errorLabel = FormDialogSupport.createErrorLabel();

        Label deadlineDateLabel = formLabel("Deadline");
        Label anchorLabel = formLabel("Anchor");
        Label offsetRowLabel = formLabel("");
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
            existing.getAnchorOffsetDays().ifPresent(o -> offsetSpinner.getValueFactory().setValue(o));
            if (existing.getAnchorEventId().isPresent() || existing.getAnchorProjectId().isPresent()) {
                anchorCheck.setSelected(true);
                offsetSeeded[0] = true;
                Optional<LocalDate> effective =
                        projectService != null
                                ? existing.effectiveDeadline(
                                        eventMap, projectService::effectiveDeadlineOf)
                                : existing.effectiveDeadline(eventMap);
                effective.or(existing::getDeadline).ifPresent(deadlinePicker::setValue);
            } else {
                existing.getDeadline().ifPresent(deadlinePicker::setValue);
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

        Runnable refreshAnchorChoices =
                () -> {
                    AnchorChoice previous = anchorCombo.getValue();
                    List<AnchorChoice> choices =
                            buildAnchorChoices(events, projectCombo.getValue(), projectService);
                    anchorCombo.setItems(FXCollections.observableArrayList(choices));
                    if (previous != null) {
                        choices.stream()
                                .filter(c -> c.id().equals(previous.id()) && c.isProject() == previous.isProject())
                                .findFirst()
                                .ifPresentOrElse(anchorCombo::setValue, () -> anchorCombo.setValue(null));
                    } else if (existing != null && anchorCheck.isSelected() && anchorCombo.getValue() == null) {
                        existing
                                .getAnchorEventId()
                                .flatMap(
                                        aid ->
                                                choices.stream()
                                                        .filter(c -> !c.isProject() && c.id().equals(aid))
                                                        .findFirst())
                                .or(
                                        () ->
                                                existing
                                                        .getAnchorProjectId()
                                                        .flatMap(
                                                                pid ->
                                                                        choices.stream()
                                                                                .filter(
                                                                                        c ->
                                                                                                c.isProject()
                                                                                                        && c.id()
                                                                                                                .equals(
                                                                                                                        pid))
                                                                                .findFirst()))
                                .ifPresent(anchorCombo::setValue);
                    }
                };

        Runnable updateOffsetText =
                () -> {
                    AnchorChoice choice = anchorCombo.getValue();
                    LocalDate due = deadlinePicker.getValue();
                    if (choice == null || due == null) {
                        offsetText.setText("");
                        offsetText.setVisible(false);
                        offsetText.setManaged(false);
                        offsetRowLabel.setVisible(false);
                        offsetRowLabel.setManaged(false);
                        return;
                    }
                    int off = ProjectTimeline.offsetDays(choice.anchorDate(), due);
                    offsetSpinner.getValueFactory().setValue(off);
                    offsetText.setText(EffectiveDeadline.describeOffset(off, choice.title()));
                    offsetText.setVisible(true);
                    offsetText.setManaged(true);
                    offsetRowLabel.setVisible(true);
                    offsetRowLabel.setManaged(true);
                };
        Runnable seedOffset =
                () -> {
                    if (offsetSeeded[0] || !anchorCheck.isSelected()) {
                        return;
                    }
                    LocalDate date = deadlinePicker.getValue();
                    AnchorChoice choice = anchorCombo.getValue();
                    if (date == null || choice == null) {
                        return;
                    }
                    offsetSpinner
                            .getValueFactory()
                            .setValue(ProjectTimeline.offsetDays(choice.anchorDate(), date));
                    offsetSeeded[0] = true;
                };
        anchorCombo
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            seedOffset.run();
                            updateOffsetText.run();
                        });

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

                        deadlineDateLabel.setVisible(deadlineHorizon);
                        deadlineDateLabel.setManaged(deadlineHorizon);
                        deadlinePicker.setVisible(deadlineHorizon);
                        deadlinePicker.setManaged(deadlineHorizon);
                        anchorCheck.setVisible(deadlineHorizon);
                        anchorCheck.setManaged(deadlineHorizon);

                        refreshAnchorChoices.run();
                        anchorLabel.setVisible(linked);
                        anchorLabel.setManaged(linked);
                        anchorCombo.setVisible(linked);
                        anchorCombo.setManaged(linked);
                        if (linked) {
                            updateOffsetText.run();
                        } else {
                            offsetText.setVisible(false);
                            offsetText.setManaged(false);
                            offsetRowLabel.setVisible(false);
                            offsetRowLabel.setManaged(false);
                        }

                        horizonHint.setText(
                                switch (h) {
                                    case BACKLOG -> "General backlog — no calendar due date";
                                    case DAILY -> "Appears every day until completed for that day";
                                    case WEEKLY_BACKLOG -> "Due any day this ISO week until completed";
                                    case WEEKLY_SCHEDULE ->
                                            "Appears on selected weekdays until completed that week";
                                    case EVENT_ANCHORED ->
                                            "Pick the due day. Optionally anchor it; WorkShop keeps the offset.";
                                    case null -> "";
                                });

                        if (!deadlineHorizon) {
                            anchorCheck.setSelected(false);
                            anchorCombo.setValue(null);
                            deadlinePicker.setValue(null);
                            offsetSeeded[0] = false;
                            offsetSpinner.getValueFactory().setValue(0);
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
        projectCombo
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            refreshAnchorChoices.run();
                            syncHorizonUi.run();
                        });
        deadlinePicker
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            if (anchorCheck.isSelected()) {
                                offsetSeeded[0] = false;
                                seedOffset.run();
                            }
                            updateOffsetText.run();
                        });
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
                                AnchorChoice choice = anchorCombo.getValue();
                                if (choice != null) {
                                    int off =
                                            offsetSpinner.getValue() != null
                                                    ? offsetSpinner.getValue()
                                                    : 0;
                                    deadlinePicker.setValue(choice.anchorDate().plusDays(off));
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
        grid.addRow(r++, offsetRowLabel, offsetText);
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

    private static List<AnchorChoice> buildAnchorChoices(
            List<CalendarEvent> events, Project project, ProjectService projectService) {
        java.util.ArrayList<AnchorChoice> choices = new java.util.ArrayList<>();
        if (project != null && projectService != null) {
            projectService
                    .effectiveDeadlineOf(project.getId())
                    .ifPresent(d -> choices.add(AnchorChoice.ofProject(project, d)));
        }
        for (CalendarEvent event : events) {
            choices.add(AnchorChoice.ofEvent(event));
        }
        return choices;
    }

    private static ListCell<AnchorChoice> anchorChoiceCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(AnchorChoice item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.toString());
            }
        };
    }

    private static String validate(
            TextField titleField,
            ComboBox<Horizon> horizonCombo,
            ComboBox<Priority> priorityCombo,
            CheckBox anchorCheck,
            DatePicker deadlinePicker,
            ComboBox<AnchorChoice> anchorCombo,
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
            if (deadlinePicker.getValue() == null) {
                return "A deadline date is required.";
            }
            if (anchorCheck.isSelected() && anchorCombo.getValue() == null) {
                return "Anchored deadlines require an event or parent project.";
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
            ComboBox<AnchorChoice> anchorCombo,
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
        String anchorProjectId = null;
        Integer off = null;
        LocalDate fixedDeadline = null;
        if (h == Horizon.EVENT_ANCHORED && anchorCheck.isSelected()) {
            AnchorChoice choice = anchorCombo.getValue();
            LocalDate due = deadlinePicker.getValue();
            if (choice != null && due != null) {
                off = ProjectTimeline.offsetDays(choice.anchorDate(), due);
                if (choice.isProject()) {
                    anchorProjectId = choice.id();
                } else {
                    anchorId = choice.id();
                }
            } else {
                off = offsetSpinner.getValue();
            }
            fixedDeadline = due;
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
                anchorProjectId,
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
