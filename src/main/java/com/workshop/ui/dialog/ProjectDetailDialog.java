package com.workshop.ui.dialog;

import com.workshop.model.CalendarEvent;
import com.workshop.model.EffectiveDeadline;
import com.workshop.model.Project;
import com.workshop.model.Task;
import com.workshop.model.enums.ProjectColor;
import com.workshop.model.enums.ProjectStatus;
import com.workshop.model.enums.TaskStatus;
import com.workshop.service.ProjectProgress;
import com.workshop.service.ProjectTimeline;
import com.workshop.service.ProjectService;
import com.workshop.service.TimelineMarker;
import com.workshop.service.ScheduleService;
import com.workshop.service.ServiceException;
import com.workshop.service.TaskService;
import com.workshop.ui.ProjectTimelinePane;
import com.workshop.ui.support.UiMenus;
import com.workshop.ui.support.UiProjectColors;

import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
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
        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(760);

        TextField titleField = new TextField();
        TextArea notesArea = new TextArea();
        notesArea.setPrefRowCount(3);
        notesArea.setWrapText(true);
        ComboBox<ProjectTiming> timingCombo = new ComboBox<>(FXCollections.observableArrayList(ProjectTiming.values()));
        timingCombo.setButtonCell(timingCell());
        timingCombo.setCellFactory(lv -> timingCell());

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
        Label deadlineDateLabel = formLabel("Deadline");
        Label offsetText = new Label();
        offsetText.setWrapText(true);
        boolean[] loadingTiming = {false};
        boolean[] offsetSeeded = {false};
        Label statusLabel = new Label();
        Label progressLabel = new Label();
        Label errorLabel = FormDialogSupport.createErrorLabel();
        Label blockLabel = FormDialogSupport.createErrorLabel();

        Label anchorLabel = formLabel("Anchor");
        Label offsetRowLabel = formLabel("");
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

        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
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
        List<CalendarEvent>[] eventCache = new List[] {List.of()};

        Runnable refreshAnchorChoices =
                () -> {
                    AnchorChoice previous = anchorCombo.getValue();
                    List<AnchorChoice> choices =
                            buildProjectAnchorChoices(current[0], eventCache[0], projectService);
                    anchorCombo.setItems(FXCollections.observableArrayList(choices));
                    if (previous != null) {
                        choices.stream()
                                .filter(c -> c.id().equals(previous.id()) && c.isProject() == previous.isProject())
                                .findFirst()
                                .ifPresentOrElse(anchorCombo::setValue, () -> anchorCombo.setValue(null));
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
        Runnable syncTiming =
                () -> {
                    boolean deadline = timingCombo.getValue() == ProjectTiming.DEADLINE;
                    boolean linked = deadline && anchorCheck.isSelected();
                    deadlineDateLabel.setVisible(deadline);
                    deadlineDateLabel.setManaged(deadline);
                    deadlinePicker.setVisible(deadline);
                    deadlinePicker.setManaged(deadline);
                    anchorCheck.setVisible(deadline);
                    anchorCheck.setManaged(deadline);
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
                            syncTiming.run();
                        });
        anchorCombo
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            if (!loadingTiming[0]) {
                                seedOffset.run();
                            }
                            updateOffsetText.run();
                        });
        deadlinePicker
                .valueProperty()
                .addListener(
                        (o, a, b) -> {
                            if (loadingTiming[0]) {
                                return;
                            }
                            if (anchorCheck.isSelected()) {
                                offsetSeeded[0] = false;
                                seedOffset.run();
                            }
                            updateOffsetText.run();
                        });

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
                    eventCache[0] = events;
                    loadingTiming[0] = true;
                    anchorCombo.setValue(null);
                    if (project.getAnchorEventId().isPresent() || project.getAnchorProjectId().isPresent()) {
                        timingCombo.setValue(ProjectTiming.DEADLINE);
                        anchorCheck.setSelected(true);
                        offsetSeeded[0] = true;
                        offsetSpinner
                                .getValueFactory()
                                .setValue(project.getAnchorOffsetDays().orElse(0));
                        deadlinePicker.setValue(
                                projectService.effectiveDeadlineOf(project.getId()).orElse(null));
                        List<AnchorChoice> choices =
                                buildProjectAnchorChoices(project, events, projectService);
                        anchorCombo.setItems(FXCollections.observableArrayList(choices));
                        project
                                .getAnchorEventId()
                                .flatMap(
                                        aid ->
                                                choices.stream()
                                                        .filter(c -> !c.isProject() && c.id().equals(aid))
                                                        .findFirst())
                                .or(
                                        () ->
                                                project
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
                    } else if (project.getDeadline().isPresent()) {
                        timingCombo.setValue(ProjectTiming.DEADLINE);
                        anchorCheck.setSelected(false);
                        offsetSeeded[0] = false;
                        deadlinePicker.setValue(project.getDeadline().orElseThrow());
                        offsetSpinner.getValueFactory().setValue(0);
                    } else {
                        timingCombo.setValue(ProjectTiming.BACKLOG);
                        anchorCheck.setSelected(false);
                        offsetSeeded[0] = false;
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
                    if (e.getButton() == MouseButton.PRIMARY
                            && e.getClickCount() == 2
                            && childList.getSelectionModel().getSelectedItem() != null) {
                        openChild(dialog, projectService, taskService, scheduleService, changed, childList, reload);
                    }
                });
        taskList.setOnMouseClicked(
                e -> {
                    if (e.getButton() == MouseButton.PRIMARY
                            && e.getClickCount() == 2
                            && taskList.getSelectionModel().getSelectedItem() != null) {
                        editTaskButton.fire();
                    }
                });
        MenuItem deleteChildItem =
                UiMenus.item(
                        "Delete child project",
                        () -> {
                            Project child = childList.getSelectionModel().getSelectedItem();
                            if (child == null
                                    || !FormDialogSupport.confirmDelete(
                                            dialogWindow(dialog),
                                            "Delete project \"" + child.getTitle() + "\"?",
                                            "Only an empty project can be deleted.")) {
                                return;
                            }
                            try {
                                projectService.delete(child.getId());
                                reload.run();
                                changed.run();
                            } catch (ServiceException ex) {
                                errorLabel.setText(ex.getMessage());
                            }
                        });
        deleteChildItem.disableProperty().bind(openChildButton.disableProperty());
        childList.setContextMenu(
                new ContextMenu(
                        menuFor(openChildButton, "Open / edit…"),
                        menuFor(addChildButton, "Add child…"),
                        new SeparatorMenuItem(),
                        deleteChildItem));
        taskList.setContextMenu(
                new ContextMenu(
                        menuFor(editTaskButton, "Edit task…"),
                        menuFor(completeTaskButton, "Complete"),
                        menuFor(addTaskButton, "Add task…"),
                        new SeparatorMenuItem(),
                        menuFor(deleteTaskButton, "Remove task")));

        saveButton.addEventFilter(
                ActionEvent.ACTION,
                e -> {
                    e.consume();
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
                                changed);
                });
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
                                        projectId,
                                        projectService)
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
                                    projectService.listAll(),
                                    null,
                                    projectService)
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
        form.addRow(r++, offsetRowLabel, offsetText);
        form.addRow(r++, formLabel("Status"), statusLabel);
        form.addRow(r++, formLabel("Progress"), progressLabel);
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
                new Label(
                        "Drag to move a deadline. Click a deadline to zoom it to the right edge. "
                                + "Click a child project marker to open that timeline.");
        timelineHint.getStyleClass().add("timeline-label");
        timelineHint.setWrapText(true);
        Button fullTimelineButton = new Button("Full timeline");
        fullTimelineButton.setVisible(false);
        fullTimelineButton.setManaged(false);
        Label timelineEmpty = new Label("This project has no deadline.");
        ProjectTimelinePane timelinePane = new ProjectTimelinePane();
        VBox timelineSection =
                new VBox(4, breadcrumb, timelineHint, fullTimelineButton, timelinePane, timelineEmpty);
        timelineSection.setVisible(false);
        timelineSection.setManaged(false);

        fullTimelineButton.setOnAction(
                e -> {
                    timelinePane.clearZoom();
                    fullTimelineButton.setVisible(false);
                    fullTimelineButton.setManaged(false);
                });
        timelinePane.setOnDeadlineZoom(
                date -> {
                    timelinePane.setZoomEnd(date);
                    fullTimelineButton.setVisible(true);
                    fullTimelineButton.setManaged(true);
                });
        timelinePane.setOnOpenChild(
                childId -> {
                    timelineFocus.add(childId);
                    timelinePane.clearZoom();
                    fullTimelineButton.setVisible(false);
                    fullTimelineButton.setManaged(false);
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
                                                    deadlinePicker.setValue(
                                                            projectService
                                                                    .effectiveDeadlineOf(fresh.getId())
                                                                    .orElse(null));
                                                    current[0].setAnchorEventId(
                                                            fresh.getAnchorEventId().orElse(null));
                                                    current[0].setAnchorProjectId(
                                                            fresh.getAnchorProjectId().orElse(null));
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
                    timeline.ifPresent(
                            t -> {
                                timelinePane.setTimeline(t);
                                if (!timelinePane.isZoomed()) {
                                    fullTimelineButton.setVisible(false);
                                    fullTimelineButton.setManaged(false);
                                }
                            });
                };

        VBox root = new VBox(10, form, timelineSection, lists, new HBox(8, completeButton, blockLabel), deleteButton);
        root.setPadding(new Insets(12));
        VBox.setVgrow(lists, Priority.ALWAYS);
        dialog.getDialogPane().setContent(root);

        reload.run();
        dialog.showAndWait();
    }

    private static MenuItem menuFor(Button button, String text) {
        MenuItem item = UiMenus.item(text, button::fire);
        item.disableProperty().bind(button.disableProperty());
        return item;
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
            ComboBox<AnchorChoice> anchorCombo,
            Spinner<Integer> offsetSpinner,
            Label errorLabel,
            ProjectService projectService,
            Runnable reload,
            Runnable changed) {
        if (project == null) {
            return;
        }
        boolean deadline = timingCombo.getValue() == ProjectTiming.DEADLINE;
        if (deadline && !anchorCheck.isSelected() && deadlinePicker.getValue() == null) {
            errorLabel.setText("A deadline date is required.");
            return;
        }
        if (deadline && anchorCheck.isSelected() && anchorCombo.getValue() == null) {
            errorLabel.setText("Anchored deadlines require an event or parent project.");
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
            AnchorChoice choice = anchorCombo.getValue();
            LocalDate due = deadlinePicker.getValue();
            if (choice.isProject()) {
                project.setAnchorEventId(null);
                project.setAnchorProjectId(choice.id());
            } else {
                project.setAnchorEventId(choice.id());
                project.setAnchorProjectId(null);
            }
            project.setAnchorOffsetDays(
                    due != null
                            ? ProjectTimeline.offsetDays(choice.anchorDate(), due)
                            : offsetSpinner.getValue());
            project.setDeadline(due);
        } else if (deadline) {
            project.setAnchorEventId(null);
            project.setAnchorProjectId(null);
            project.setAnchorOffsetDays(null);
            project.setDeadline(deadlinePicker.getValue());
        } else {
            project.setAnchorEventId(null);
            project.setAnchorProjectId(null);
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

    private static List<AnchorChoice> buildProjectAnchorChoices(
            Project project, List<CalendarEvent> events, ProjectService projectService) {
        List<AnchorChoice> choices = new ArrayList<>();
        if (project != null) {
            project
                    .getParentProjectId()
                    .flatMap(projectService::findById)
                    .ifPresent(
                            parent ->
                                    projectService
                                            .effectiveDeadlineOf(parent.getId())
                                            .ifPresent(
                                                    d -> choices.add(AnchorChoice.ofProject(parent, d))));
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
