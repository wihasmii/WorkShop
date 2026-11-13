package com.nexus.ui.dialog;

import com.nexus.model.CalendarEvent;
import com.nexus.model.Project;
import com.nexus.model.Task;
import com.nexus.model.enums.ProjectColor;
import com.nexus.model.enums.ProjectStatus;
import com.nexus.model.enums.TaskStatus;
import com.nexus.service.ProjectProgress;
import com.nexus.service.ProjectTimeline;
import com.nexus.service.ProjectService;
import com.nexus.service.TimelineMarker;
import com.nexus.service.ScheduleService;
import com.nexus.service.ServiceException;
import com.nexus.service.TaskService;
import com.nexus.ui.ProjectTimelinePane;
import com.nexus.ui.support.UiProjectColors;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Modal project window: notes, backlog or event anchor, children, tasks, and completion. */
public final class ProjectDetailDialog {

    private ProjectDetailDialog() {}

    public static void show(
            Window owner,
            String projectId,
            ProjectService projectService,
            TaskService taskService,
            ScheduleService scheduleService,
            Runnable onChange) {
        if (projectService.findById(projectId).isEmpty()) {
            return;
        }
        Runnable changed = onChange != null ? onChange : () -> {};

        Dialog<Void> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle("Project");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(760);

        TextField titleField = new TextField();
        TextArea notesArea = new TextArea();
        notesArea.setPrefRowCount(3);
        notesArea.setWrapText(true);
        ComboBox<ProjectTiming> timingCombo = new ComboBox<>(FXCollections.observableArrayList(ProjectTiming.values()));
        timingCombo.setButtonCell(timingCell());
        timingCombo.setCellFactory(lv -> timingCell());

        ComboBox<CalendarEvent> anchorCombo = new ComboBox<>();
        anchorCombo.setMaxWidth(Double.MAX_VALUE);
        anchorCombo.setCellFactory(lv -> eventCell());
        anchorCombo.setButtonCell(eventCell());
        Spinner<Integer> offsetSpinner =
                new Spinner<>(
                        new SpinnerValueFactory.IntegerSpinnerValueFactory(
                                ProjectTimeline.MIN_OFFSET_DAYS,
                                ProjectTimeline.MAX_OFFSET_DAYS,
                                0));
        DatePicker deadlinePicker = new DatePicker();
        CheckBox anchorCheck = new CheckBox("Anchor to event");
        Label deadlineDateLabel = formLabel("Deadline");
        Label deadlinePreview = new Label("—");
        boolean[] loadingTiming = {false};
        boolean[] offsetSeeded = {false};
        Label statusLabel = new Label();
        Label progressLabel = new Label();
        Label errorLabel = FormDialogSupport.createErrorLabel();
        Label blockLabel = FormDialogSupport.createErrorLabel();

        Label anchorLabel = formLabel("Anchor event");
        Label offsetLabel = formLabel("Offset days");
        Label deadlineLabel = formLabel("Effective deadline");
        Label colorLabel = formLabel("Color");
        ComboBox<ProjectColor> colorCombo = new ComboBox<>();
        colorCombo.getItems().setAll(ProjectColor.values());
        colorCombo.setMaxWidth(Double.MAX_VALUE);
        colorCombo.setCellFactory(lv -> colorCell());
        colorCombo.setButtonCell(colorCell());

        ListView<Project> childList = new ListView<>();
        childList.setPrefHeight(180);
        childList.setPlaceholder(new Label("No child projects."));
        childList.setCellFactory(lv -> doneCell(ProjectDetailDialog::childText, Project::getStatus));

        ListView<Task> taskList = new ListView<>();
        taskList.setPrefHeight(180);
        taskList.setPlaceholder(new Label("No tasks in this project."));
        taskList.setCellFactory(
                lv ->
                        new ListCell<>() {
                            @Override
                            protected void updateItem(Task item, boolean empty) {
                                super.updateItem(item, empty);
                                getStyleClass().remove("item-done");
                                if (empty || item == null) {
                                    setText(null);
                                    setGraphic(null);
                                    return;
                                }
                                boolean done = item.getStatus() == TaskStatus.DONE;
                                setText(done ? item.getTitle() + "  ✓" : item.getTitle());
                                projectService
                                        .rootColor(item.getProjectId().orElse(null))
                                        .ifPresentOrElse(
                                                color -> setGraphic(UiProjectColors.bar(color)),
                                                () -> setGraphic(null));
                                if (done) {
                                    getStyleClass().add("item-done");
                                }
                            }
                        });

        Button saveButton = new Button("Save");
        Button addChildButton = new Button("Add child");
        Button openChildButton = new Button("Open");
        Button addTaskButton = new Button("Add task");
        Button editTaskButton = new Button("Edit");
        Button completeTaskButton = new Button("Complete");
        Button deleteTaskButton = new Button("Remove");
        Button completeButton = new Button("Mark complete");
        Button deleteButton = new Button("Delete");
        openChildButton.setDisable(true);
        editTaskButton.setDisable(true);
        completeTaskButton.setDisable(true);
        deleteTaskButton.setDisable(true);

        Project[] current = new Project[1];

        Runnable updatePreview =
                () -> {
                    CalendarEvent event = anchorCombo.getValue();
                    if (event == null) {
                        deadlinePreview.setText("—");
                    } else {
                        int off = offsetSpinner.getValue() != null ? offsetSpinner.getValue() : 0;
                        deadlinePreview.setText(event.getEventDate().plusDays(off).toString());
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
        Runnable syncTiming =
                () -> {
                    boolean deadline = timingCombo.getValue() == ProjectTiming.DEADLINE;
                    boolean linked = deadline && anchorCheck.isSelected();
                    deadlineDateLabel.setVisible(deadline && !linked);
                    deadlineDateLabel.setManaged(deadline && !linked);
                    deadlinePicker.setVisible(deadline && !linked);
                    deadlinePicker.setManaged(deadline && !linked);
                    anchorCheck.setVisible(deadline);
                    anchorCheck.setManaged(deadline);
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
                    if (linked && anchorCombo.getItems().isEmpty()) {
                        deadlinePreview.setText("— (add an event on the Schedule tab first)");
                    } else if (linked) {
                        updatePreview.run();
                    }
                };
        timingCombo
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            if (loadingTiming[0]) {
                                return;
                            }
                            if (b != ProjectTiming.DEADLINE) {
                                anchorCheck.setSelected(false);
                                deadlinePicker.setValue(null);
                                anchorCombo.setValue(null);
                                offsetSeeded[0] = false;
                            }
                            syncTiming.run();
                        });
        anchorCheck
                .selectedProperty()
                .addListener(
                        (o, was, selected) -> {
                            if (loadingTiming[0]) {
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
                            syncTiming.run();
                        });
        anchorCombo
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            if (!loadingTiming[0]) {
                                seedOffset.run();
                            }
                            updatePreview.run();
                        });
        offsetSpinner.valueProperty().addListener((o, a, b) -> updatePreview.run());

        Runnable[] refreshTimeline = new Runnable[] {() -> {}};
        List<String> timelineFocus = new ArrayList<>();
        timelineFocus.add(projectId);

        Runnable reload =
                () -> {
                    Optional<Project> loaded = projectService.findById(projectId);
                    if (loaded.isEmpty()) {
                        dialog.close();
                        return;
                    }
                    Project project = loaded.get();
                    current[0] = project;
                    dialog.setTitle(project.getTitle());
                    titleField.setText(project.getTitle());
                    notesArea.setText(project.getNotes().orElse(""));
                    List<CalendarEvent> events =
                            scheduleService.listEventsForAnchorPicker(project.getAnchorEventId().orElse(null));
                    anchorCombo.setItems(FXCollections.observableArrayList(events));
                    loadingTiming[0] = true;
                    if (project.getAnchorEventId().isPresent()) {
                        timingCombo.setValue(ProjectTiming.DEADLINE);
                        anchorCheck.setSelected(true);
                        offsetSeeded[0] = true;
                        deadlinePicker.setValue(null);
                        events.stream()
                                .filter(e -> e.getId().equals(project.getAnchorEventId().orElse(null)))
                                .findFirst()
                                .ifPresent(anchorCombo::setValue);
                        offsetSpinner
                                .getValueFactory()
                                .setValue(project.getAnchorOffsetDays().orElse(0));
                    } else if (project.getDeadline().isPresent()) {
                        timingCombo.setValue(ProjectTiming.DEADLINE);
                        anchorCheck.setSelected(false);
                        offsetSeeded[0] = false;
                        anchorCombo.setValue(null);
                        deadlinePicker.setValue(project.getDeadline().orElseThrow());
                        offsetSpinner.getValueFactory().setValue(0);
                    } else {
                        timingCombo.setValue(ProjectTiming.BACKLOG);
                        anchorCheck.setSelected(false);
                        offsetSeeded[0] = false;
                        anchorCombo.setValue(null);
                        deadlinePicker.setValue(null);
                        offsetSpinner.getValueFactory().setValue(0);
                    }
                    loadingTiming[0] = false;
                    syncTiming.run();
                    boolean root = project.getParentProjectId().isEmpty();
                    colorLabel.setVisible(root);
                    colorLabel.setManaged(root);
                    colorCombo.setVisible(root);
                    colorCombo.setManaged(root);
                    if (root) {
                        colorCombo.setValue(
                                project.getColor().orElseGet(() -> ProjectColor.fallback(project.getId())));
                    }
                    statusLabel.setText(project.getStatus().name());
                    ProjectProgress progress = projectService.progress(projectId);
                    progressLabel.setText(progress.completed() + " / " + progress.total());
                    Optional<String> block = projectService.completionBlockReason(projectId);
                    boolean done = project.getStatus() == ProjectStatus.DONE;
                    completeButton.setDisable(done || block.isPresent());
                    blockLabel.setText(done ? "" : block.orElse(""));
                    childList.setItems(FXCollections.observableArrayList(projectService.listChildren(projectId)));
                    List<Task> tasks = new ArrayList<>(taskService.listTasksInProject(projectId));
                    tasks.sort(
                            Comparator.comparing((Task t) -> t.getStatus() == TaskStatus.DONE)
                                    .thenComparing(Task::getTitle, String.CASE_INSENSITIVE_ORDER));
                    taskList.setItems(FXCollections.observableArrayList(tasks));
                    syncTiming.run();
                    errorLabel.setText("");
                    refreshTimeline[0].run();
                };

        childList
                .getSelectionModel()
                .selectedItemProperty()
                .addListener((o, a, b) -> openChildButton.setDisable(b == null));
        taskList
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            editTaskButton.setDisable(b == null);
                            deleteTaskButton.setDisable(b == null);
                            completeTaskButton.setDisable(b == null || b.getStatus() == TaskStatus.DONE);
                        });
        childList.setOnMouseClicked(
                e -> {
                    if (e.getClickCount() == 2 && childList.getSelectionModel().getSelectedItem() != null) {
                        openChild(dialog, projectService, taskService, scheduleService, changed, childList, reload);
                    }
                });

        saveButton.setOnAction(
                e ->
                        save(
                                current[0],
                                titleField,
                                notesArea,
                                colorCombo,
                                timingCombo,
                                anchorCheck,
                                deadlinePicker,
                                anchorCombo,
                                offsetSpinner,
                                errorLabel,
                                projectService,
                                reload,
                                changed));
        addChildButton.setOnAction(
                e ->
                        AddProjectDialog.show(dialogWindow(dialog))
                                .ifPresent(
                                        title -> {
                                            try {
                                                projectService.create(title, null, projectId, null, null);
                                                reload.run();
                                                changed.run();
                                            } catch (ServiceException ex) {
                                                errorLabel.setText(ex.getMessage());
                                            }
                                        }));
        openChildButton.setOnAction(
                e -> openChild(dialog, projectService, taskService, scheduleService, changed, childList, reload));
        addTaskButton.setOnAction(
                e ->
                        TaskFormDialog.show(
                                        dialogWindow(dialog),
                                        null,
                                        scheduleService.listEventsForAnchorPicker(null),
                                        projectService.listAll(),
                                        projectId)
                                .ifPresent(
                                        task -> {
                                            try {
                                                taskService.insertTask(task);
                                                reload.run();
                                                changed.run();
                                            } catch (ServiceException ex) {
                                                errorLabel.setText(ex.getMessage());
                                            }
                                        }));
        editTaskButton.setOnAction(
                e -> {
                    Task selected = taskList.getSelectionModel().getSelectedItem();
                    if (selected == null) {
                        return;
                    }
                    TaskFormDialog.show(
                                    dialogWindow(dialog),
                                    selected,
                                    scheduleService.listEventsForAnchorPicker(selected.getAnchorEventId().orElse(null)),
                                    projectService.listAll())
                            .ifPresent(
                                    task -> {
                                        try {
                                            taskService.updateTask(task);
                                            reload.run();
                                            changed.run();
                                        } catch (ServiceException ex) {
                                            errorLabel.setText(ex.getMessage());
                                        }
                                    });
                });
        completeTaskButton.setOnAction(
                e -> {
                    Task selected = taskList.getSelectionModel().getSelectedItem();
                    if (selected == null || selected.getStatus() == TaskStatus.DONE) {
                        return;
                    }
                    try {
                        taskService.completeTask(selected.getId(), LocalDate.now());
                        reload.run();
                        changed.run();
                    } catch (ServiceException ex) {
                        errorLabel.setText(ex.getMessage());
                    }
                });
        deleteTaskButton.setOnAction(
                e -> {
                    Task selected = taskList.getSelectionModel().getSelectedItem();
                    if (selected == null) {
                        return;
                    }
                    if (!FormDialogSupport.confirmDelete(
                            dialogWindow(dialog),
                            "Remove task \"" + selected.getTitle() + "\"?",
                            "This deletes the task.")) {
                        return;
                    }
                    try {
                        taskService.deleteTask(selected.getId());
                        reload.run();
                        changed.run();
                    } catch (ServiceException ex) {
                        errorLabel.setText(ex.getMessage());
                    }
                });
        completeButton.setOnAction(
                e -> {
                    try {
                        projectService.complete(projectId);
                        reload.run();
                        changed.run();
                    } catch (ServiceException ex) {
                        blockLabel.setText(ex.getMessage());
                    }
                });
        deleteButton.setOnAction(
                e -> {
                    Project project = current[0];
                    if (project == null) {
                        return;
                    }
                    if (!FormDialogSupport.confirmDelete(
                            dialogWindow(dialog),
                            "Delete project \"" + project.getTitle() + "\"?",
                            "Only an empty project can be deleted.")) {
                        return;
                    }
                    try {
                        projectService.delete(projectId);
                        changed.run();
                        dialog.close();
                    } catch (ServiceException ex) {
                        errorLabel.setText(ex.getMessage());
                    }
                });

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints fieldCol = new ColumnConstraints();
        fieldCol.setHgrow(Priority.ALWAYS);
        fieldCol.setFillWidth(true);
        form.getColumnConstraints().addAll(labelCol, fieldCol);
        int r = 0;
        form.addRow(r++, formLabel("Title"), titleField);
        form.addRow(r++, colorLabel, colorCombo);
        form.addRow(r++, formLabel("Notes"), notesArea);
        form.addRow(r++, formLabel("Timing"), timingCombo);
        form.addRow(r++, deadlineDateLabel, deadlinePicker);
        form.addRow(r++, formLabel(""), anchorCheck);
        form.addRow(r++, anchorLabel, anchorCombo);
        form.addRow(r++, offsetLabel, offsetSpinner);
        form.addRow(r++, deadlineLabel, deadlinePreview);
        form.addRow(r++, formLabel("Status"), statusLabel);
        form.addRow(r++, formLabel("Progress"), progressLabel);
        form.add(saveButton, 1, r++);
        FormDialogSupport.addErrorRow(form, r, errorLabel);

        VBox childBox = new VBox(6, section("Child projects"), childList, new HBox(8, addChildButton, openChildButton));
        VBox taskBox =
                new VBox(
                        6,
                        section("Tasks"),
                        taskList,
                        new HBox(8, addTaskButton, editTaskButton, completeTaskButton, deleteTaskButton));
        HBox.setHgrow(childBox, Priority.ALWAYS);
        HBox.setHgrow(taskBox, Priority.ALWAYS);
        VBox.setVgrow(childList, Priority.ALWAYS);
        VBox.setVgrow(taskList, Priority.ALWAYS);
        HBox lists = new HBox(12, childBox, taskBox);

        HBox breadcrumb = new HBox(6);
        breadcrumb.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label timelineHint =
                new Label("Drag a marker to move its deadline. Click a project marker to open that timeline.");
        timelineHint.getStyleClass().add("timeline-label");
        timelineHint.setWrapText(true);
        Label timelineEmpty = new Label("This project has no deadline.");
        ProjectTimelinePane timelinePane = new ProjectTimelinePane();
        VBox timelineSection = new VBox(4, breadcrumb, timelineHint, timelinePane, timelineEmpty);
        timelineSection.setVisible(false);
        timelineSection.setManaged(false);

        timelinePane.setOnOpenChild(
                childId -> {
                    timelineFocus.add(childId);
                    refreshTimeline[0].run();
                });
        timelinePane.setOnMove(
                (marker, date) -> {
                    try {
                        if (marker.kind() == TimelineMarker.Kind.TASK) {
                            taskService.setEffectiveDeadline(marker.id(), date);
                        } else {
                            projectService.setEffectiveDeadline(marker.id(), date);
                            if (projectId.equals(marker.id()) && current[0] != null) {
                                projectService
                                        .findById(projectId)
                                        .ifPresent(
                                                fresh -> {
                                                    if (fresh.getAnchorEventId().isPresent()) {
                                                        fresh.getAnchorOffsetDays()
                                                                .ifPresent(
                                                                        offset ->
                                                                                offsetSpinner
                                                                                        .getValueFactory()
                                                                                        .setValue(offset));
                                                    } else {
                                                        deadlinePicker.setValue(fresh.getDeadline().orElse(null));
                                                    }
                                                    current[0].setAnchorEventId(
                                                            fresh.getAnchorEventId().orElse(null));
                                                    current[0].setAnchorOffsetDays(
                                                            fresh.getAnchorOffsetDays().orElse(null));
                                                    current[0].setDeadline(fresh.getDeadline().orElse(null));
                                                });
                            }
                        }
                        changed.run();
                        refreshTimeline[0].run();
                    } catch (ServiceException ex) {
                        errorLabel.setText(ex.getMessage());
                        refreshTimeline[0].run();
                    }
                });

        refreshTimeline[0] =
                () -> {
                    while (timelineFocus.size() > 1
                            && projectService.findById(timelineFocus.get(timelineFocus.size() - 1)).isEmpty()) {
                        timelineFocus.remove(timelineFocus.size() - 1);
                    }
                    breadcrumb.getChildren().clear();
                    boolean nested = timelineFocus.size() > 1;
                    breadcrumb.setVisible(nested);
                    breadcrumb.setManaged(nested);
                    if (nested) {
                        for (int i = 0; i < timelineFocus.size(); i++) {
                            int index = i;
                            String id = timelineFocus.get(i);
                            String title =
                                    projectService.findById(id).map(Project::getTitle).orElse("Project");
                            Button crumb = new Button(title);
                            crumb.setOnAction(
                                    e -> {
                                        while (timelineFocus.size() > index + 1) {
                                            timelineFocus.remove(timelineFocus.size() - 1);
                                        }
                                        refreshTimeline[0].run();
                                    });
                            if (i > 0) {
                                breadcrumb.getChildren().add(new Label("›"));
                            }
                            breadcrumb.getChildren().add(crumb);
                        }
                    }
                    String focusId = timelineFocus.get(timelineFocus.size() - 1);
                    Optional<ProjectTimeline> timeline = projectService.timeline(focusId, LocalDate.now());
                    boolean show = timeline.isPresent() || nested;
                    timelineSection.setVisible(show);
                    timelineSection.setManaged(show);
                    timelinePane.setVisible(timeline.isPresent());
                    timelinePane.setManaged(timeline.isPresent());
                    timelineEmpty.setVisible(timeline.isEmpty());
                    timelineEmpty.setManaged(timeline.isEmpty());
                    timelineHint.setVisible(timeline.isPresent());
                    timelineHint.setManaged(timeline.isPresent());
                    timeline.ifPresent(timelinePane::setTimeline);
                };

        VBox root = new VBox(10, form, timelineSection, lists, new HBox(8, completeButton, blockLabel), deleteButton);
        root.setPadding(new Insets(12));
        VBox.setVgrow(lists, Priority.ALWAYS);
        dialog.getDialogPane().setContent(root);

        reload.run();
        dialog.showAndWait();
    }

    private static void openChild(
            Dialog<?> dialog,
            ProjectService projectService,
            TaskService taskService,
            ScheduleService scheduleService,
            Runnable changed,
            ListView<Project> childList,
            Runnable reload) {
        Project child = childList.getSelectionModel().getSelectedItem();
        if (child == null) {
            return;
        }
        show(dialogWindow(dialog), child.getId(), projectService, taskService, scheduleService, changed);
        reload.run();
        changed.run();
    }

    private static void save(
            Project project,
            TextField titleField,
            TextArea notesArea,
            ComboBox<ProjectColor> colorCombo,
            ComboBox<ProjectTiming> timingCombo,
            CheckBox anchorCheck,
            DatePicker deadlinePicker,
            ComboBox<CalendarEvent> anchorCombo,
            Spinner<Integer> offsetSpinner,
            Label errorLabel,
            ProjectService projectService,
            Runnable reload,
            Runnable changed) {
        if (project == null) {
            return;
        }
        boolean deadline = timingCombo.getValue() == ProjectTiming.DEADLINE;
        if (deadline && anchorCheck.isSelected() && anchorCombo.getValue() == null) {
            errorLabel.setText("Anchored deadlines require an event.");
            return;
        }
        if (deadline && !anchorCheck.isSelected() && deadlinePicker.getValue() == null) {
            errorLabel.setText("A deadline date is required.");
            return;
        }
        project.setTitle(titleField.getText() == null ? "" : titleField.getText());
        if (project.getParentProjectId().isEmpty()) {
            project.setColor(colorCombo.getValue());
        } else {
            project.setColor(null);
        }
        String notes = notesArea.getText() == null ? "" : notesArea.getText().strip();
        project.setNotes(notes.isEmpty() ? null : notes);
        if (deadline && anchorCheck.isSelected()) {
            project.setAnchorEventId(anchorCombo.getValue().getId());
            project.setAnchorOffsetDays(offsetSpinner.getValue());
            project.setDeadline(null);
        } else if (deadline) {
            project.setAnchorEventId(null);
            project.setAnchorOffsetDays(null);
            project.setDeadline(deadlinePicker.getValue());
        } else {
            project.setAnchorEventId(null);
            project.setAnchorOffsetDays(null);
            project.setDeadline(null);
        }
        try {
            projectService.update(project);
            reload.run();
            changed.run();
        } catch (ServiceException ex) {
            errorLabel.setText(ex.getMessage());
        }
    }

    private static ListCell<Project> doneCell(
            java.util.function.Function<Project, String> text, java.util.function.Function<Project, ProjectStatus> status) {
        return new ListCell<>() {
            @Override
            protected void updateItem(Project item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("item-done");
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                boolean done = status.apply(item) == ProjectStatus.DONE;
                setText(text.apply(item));
                if (done) {
                    getStyleClass().add("item-done");
                }
            }
        };
    }

    private static String childText(Project project) {
        return project.getStatus() == ProjectStatus.DONE ? project.getTitle() + "  ✓" : project.getTitle();
    }

    private static ListCell<ProjectTiming> timingCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(ProjectTiming item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.label);
            }
        };
    }

    private static ListCell<CalendarEvent> eventCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(CalendarEvent item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getTitle() + " — " + item.getEventDate());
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

    private static Label formLabel(String text) {
        Label label = new Label(text);
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    private static Label section(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("section-label");
        return label;
    }

    private static Window dialogWindow(Dialog<?> dialog) {
        if (dialog.getDialogPane().getScene() == null) {
            return dialog.getOwner();
        }
        return dialog.getDialogPane().getScene().getWindow();
    }

    private enum ProjectTiming {
        BACKLOG("Backlog"),
        DEADLINE("Deadline");

        private final String label;

        ProjectTiming(String label) {
            this.label = label;
        }
    }
}
