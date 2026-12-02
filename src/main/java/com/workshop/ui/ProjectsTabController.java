package com.workshop.ui;

import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;
import com.workshop.model.ProjectNode;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.ProjectStatus;
import com.workshop.model.enums.TaskStatus;
import com.workshop.service.ProjectService;
import com.workshop.service.ScheduleService;
import com.workshop.service.ServiceException;
import com.workshop.service.TaskService;
import com.workshop.service.WeeklyScheduleRrule;
import com.workshop.ui.dialog.AddProjectDialog;
import com.workshop.ui.dialog.FormDialogSupport;
import com.workshop.ui.dialog.ProjectDetailDialog;
import com.workshop.ui.dialog.TaskFormDialog;
import com.workshop.ui.support.UiIcons;
import com.workshop.ui.support.UiMenus;
import com.workshop.ui.support.UiProjectColors;
import com.workshop.ui.support.UiSupport;
import com.workshop.ui.support.UiTooltips;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Projects tree plus miscellaneous (or all) tasks. Click a project to open its detail window. */
public final class ProjectsTabController {

    private final ScheduleService scheduleService;
    private final TaskService taskService;
    private final ProjectService projectService;

    private DailyViewRefresher dailyRefresher = () -> {};
    private boolean treeBuilt;
    private Map<String, String> projectTitles = Map.of();

    @FXML private TreeView<Project> projectTree;
    @FXML private Label taskPaneTitle;
    @FXML private CheckBox showAllTasks;

    @FXML private TableView<Task> taskTable;
    @FXML private TableColumn<Task, String> taskTitleColumn;
    @FXML private TableColumn<Task, String> taskProjectColumn;
    @FXML private TableColumn<Task, String> taskHorizonColumn;
    @FXML private TableColumn<Task, String> taskPriorityColumn;
    @FXML private TableColumn<Task, String> taskRruleColumn;

    @FXML private TableView<Task> recentTable;
    @FXML private TableColumn<Task, String> recentTitleColumn;
    @FXML private TableColumn<Task, String> recentHorizonColumn;
    @FXML private TableColumn<Task, String> recentCompletedColumn;

    public ProjectsTabController(
            ScheduleService scheduleService, TaskService taskService, ProjectService projectService) {
        this.scheduleService = scheduleService;
        this.taskService = taskService;
        this.projectService = projectService;
    }

    public void setDailyRefresher(DailyViewRefresher dailyRefresher) {
        this.dailyRefresher = dailyRefresher != null ? dailyRefresher : () -> {};
    }

    @FXML
    private void initialize() {
        projectTree.setCellFactory(tv -> projectCell());
        projectTree.setShowRoot(false);

        taskTitleColumn.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getTitle()));
        taskTitleColumn.setCellFactory(col -> titleCell());
        taskProjectColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(projectTitle(cd.getValue())));
        taskHorizonColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(cd.getValue().getHorizon().name()));
        taskHorizonColumn.setCellFactory(col -> horizonCell());
        taskPriorityColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(cd.getValue().getPriority().name()));
        taskPriorityColumn.setCellFactory(col -> priorityCell());
        taskRruleColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(scheduleSummary(cd.getValue())));

        recentTitleColumn.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getTitle()));
        recentHorizonColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(cd.getValue().getHorizon().name()));
        recentHorizonColumn.setCellFactory(col -> horizonCell());
        recentCompletedColumn.setCellValueFactory(
                cd ->
                        new SimpleStringProperty(
                                cd.getValue().getLastCompleted().map(Object::toString).orElse("")));

        taskTable.setRowFactory(tv -> taskRow());
        recentTable.setRowFactory(tv -> taskRow());

        taskTable
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b != null) {
                                recentTable.getSelectionModel().clearSelection();
                            }
                        });
        recentTable
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b != null) {
                                taskTable.getSelectionModel().clearSelection();
                            }
                        });

        refresh();
    }

    public void refresh() {
        refreshTree();
        refreshTaskTables();
    }

    @FXML
    private void onProjectAdd() {
        AddProjectDialog.show(stage())
                .ifPresent(
                        title -> {
                            try {
                                projectService.create(title, null, null, null, null);
                                refreshTree();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create project", ex);
                            }
                        });
    }

    @FXML
    private void onShowAllTasks() {
        refreshTaskTables();
    }

    @FXML
    private void onTaskAdd() {
        TaskFormDialog.show(
                        stage(),
                        null,
                        scheduleService.listEventsForAnchorPicker(null),
                        projectService.listAll(),
                        null,
                        projectService)
                .ifPresent(
                        t -> {
                            try {
                                taskService.insertTask(t);
                                refreshTaskTables();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create task", ex);
                            }
                        });
    }

    @FXML
    private void onTaskEdit() {
        editTask(taskTable.getSelectionModel().getSelectedItem());
    }

    private void editTask(Task sel) {
        if (sel == null) {
            return;
        }
        String anchorId = sel.getAnchorEventId().orElse(null);
        TaskFormDialog.show(
                        stage(),
                        sel,
                        scheduleService.listEventsForAnchorPicker(anchorId),
                        projectService.listAll(),
                        null,
                        projectService)
                .ifPresent(
                        t -> {
                            try {
                                taskService.updateTask(t);
                                refreshTaskTables();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update task", ex);
                            }
                        });
    }

    @FXML
    private void onTaskDelete() {
        deleteTask(selectedTask());
    }

    private void completeTask(Task sel) {
        if (sel == null) {
            return;
        }
        try {
            taskService.completeTask(sel.getId(), LocalDate.now());
            refreshTaskTables();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not complete task", ex);
        }
    }

    private void addSubProject(Project parent) {
        AddProjectDialog.show(stage())
                .ifPresent(
                        title -> {
                            try {
                                projectService.create(title, null, parent.getId(), null, null);
                                refreshTree();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create project", ex);
                            }
                        });
    }

    private void completeProject(Project project) {
        try {
            projectService.complete(project.getId());
            refresh();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not complete project", ex);
        }
    }

    private void deleteProject(Project project) {
        if (!FormDialogSupport.confirmDelete(
                stage(),
                "Delete project \"" + project.getTitle() + "\"?",
                "Only an empty project can be deleted.")) {
            return;
        }
        try {
            projectService.delete(project.getId());
            refresh();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete project", ex);
        }
    }

    private ContextMenu projectContextMenu(Project project) {
        boolean done = project.getStatus() == ProjectStatus.DONE;
        return new ContextMenu(
                UiMenus.item("Open / edit…", () -> openProject(project)),
                UiMenus.item("Add sub-project…", () -> addSubProject(project)),
                UiMenus.item(
                        "Mark complete",
                        done || !projectService.canComplete(project.getId()),
                        () -> completeProject(project)),
                new SeparatorMenuItem(),
                UiMenus.item("Delete project", () -> deleteProject(project)));
    }

    private ContextMenu taskContextMenu(Task task) {
        return new ContextMenu(
                UiMenus.item("Edit task…", () -> editTask(task)),
                UiMenus.item(
                        "Complete", task.getStatus() == TaskStatus.DONE, () -> completeTask(task)),
                new SeparatorMenuItem(),
                UiMenus.item("Delete task", () -> deleteTask(task)));
    }

    private void deleteTask(Task sel) {
        if (sel == null) {
            return;
        }
        if (!FormDialogSupport.confirmDelete(
                stage(), "Delete task \"" + sel.getTitle() + "\"?", "This cannot be undone.")) {
            return;
        }
        try {
            taskService.deleteTask(sel.getId());
            refreshTaskTables();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete task", ex);
        }
    }

    @FXML
    private void onTaskRefresh() {
        refresh();
    }

    private void refreshTree() {
        Set<String> expanded = new HashSet<>();
        String selectedId = null;
        TreeItem<Project> previous = projectTree.getRoot();
        if (previous != null) {
            collectExpanded(previous, expanded);
            TreeItem<Project> selected = projectTree.getSelectionModel().getSelectedItem();
            if (selected != null && selected.getValue() != null) {
                selectedId = selected.getValue().getId();
            }
        }

        TreeItem<Project> root = new TreeItem<>();
        root.setExpanded(true);
        for (ProjectNode node : projectService.getTree()) {
            root.getChildren().add(toItem(node, expanded));
        }
        projectTree.setRoot(root);
        if (selectedId != null) {
            selectById(root, selectedId);
        }
        treeBuilt = true;
    }

    private TreeItem<Project> toItem(ProjectNode node, Set<String> expanded) {
        TreeItem<Project> item = new TreeItem<>(node.project());
        item.setExpanded(!treeBuilt || expanded.contains(node.project().getId()));
        for (ProjectNode child : node.children()) {
            item.getChildren().add(toItem(child, expanded));
        }
        return item;
    }

    private void collectExpanded(TreeItem<Project> item, Set<String> expanded) {
        if (item.getValue() != null && item.isExpanded()) {
            expanded.add(item.getValue().getId());
        }
        for (TreeItem<Project> child : item.getChildren()) {
            collectExpanded(child, expanded);
        }
    }

    private boolean selectById(TreeItem<Project> item, String id) {
        if (item.getValue() != null && id.equals(item.getValue().getId())) {
            projectTree.getSelectionModel().select(item);
            return true;
        }
        for (TreeItem<Project> child : item.getChildren()) {
            if (selectById(child, id)) {
                return true;
            }
        }
        return false;
    }

    private void refreshTaskTables() {
        boolean all = showAllTasks.isSelected();
        taskPaneTitle.setText(all ? "All tasks" : "Miscellaneous tasks");
        taskProjectColumn.setVisible(all);

        projectTitles =
                projectService.listAll().stream()
                        .collect(Collectors.toMap(Project::getId, Project::getTitle, (a, b) -> a, HashMap::new));

        List<Task> catalog =
                all ? taskService.listCatalogTasks() : taskService.listMiscellaneousTasks();
        taskTable.setItems(FXCollections.observableArrayList(catalog));
        if (catalog.isEmpty()) {
            taskTable.setPlaceholder(
                    UiSupport.emptyStateLabel(
                            all ? "No open tasks." : "No miscellaneous tasks. Click Add task."));
        }

        List<Task> recent = taskService.listRecentlyCompleted();
        recentTable.setItems(FXCollections.observableArrayList(recent));
        if (recent.isEmpty()) {
            recentTable.setPlaceholder(
                    UiSupport.emptyStateLabel("No completed miscellaneous tasks yet."));
        }
    }

    private String projectTitle(Task task) {
        return task.getProjectId().map(id -> projectTitles.getOrDefault(id, "")).orElse("");
    }

    private Task selectedTask() {
        Task fromCatalog = taskTable.getSelectionModel().getSelectedItem();
        if (fromCatalog != null) {
            return fromCatalog;
        }
        return recentTable.getSelectionModel().getSelectedItem();
    }

    private TableRow<Task> taskRow() {
        TableRow<Task> row = new TableRow<>();
        row.itemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b == null) {
                                row.setTooltip(null);
                                row.setContextMenu(null);
                            } else {
                                UiTooltips.setOn(row, UiTooltips.forTask(b, eventMap()));
                                row.setContextMenu(taskContextMenu(b));
                            }
                        });
        row.setOnMouseClicked(
                ev -> {
                    if (ev.getButton() == MouseButton.PRIMARY
                            && ev.getClickCount() == 2
                            && row.getItem() != null) {
                        editTask(row.getItem());
                    }
                });
        return row;
    }

    private TableCell<Task, String> titleCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String title, boolean empty) {
                super.updateItem(title, empty);
                if (empty || title == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                setText(title);
                Task task = getTableRow() == null ? null : getTableRow().getItem();
                if (task == null) {
                    setGraphic(null);
                    return;
                }
                projectService
                        .rootColor(task.getProjectId().orElse(null))
                        .ifPresentOrElse(color -> setGraphic(UiProjectColors.bar(color)), () -> setGraphic(null));
            }
        };
    }

    private TreeCell<Project> projectCell() {
        return new TreeCell<>() {
            {
                addEventFilter(MouseEvent.MOUSE_CLICKED, this::onClick);
            }

            private void onClick(MouseEvent event) {
                if (event.getButton() != MouseButton.PRIMARY || isEmpty() || getItem() == null) {
                    return;
                }
                if (clickedDisclosure(event.getPickResult().getIntersectedNode())) {
                    return;
                }
                if (event.getClickCount() != 2) {
                    return;
                }
                event.consume();
                Project project = getItem();
                Platform.runLater(() -> openProject(project));
            }

            @Override
            protected void updateItem(Project item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("project-done");
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setContextMenu(null);
                    return;
                }
                setContextMenu(projectContextMenu(item));
                projectService
                        .rootColor(item.getId())
                        .ifPresentOrElse(color -> setGraphic(UiProjectColors.bar(color)), () -> setGraphic(null));
                if (item.getStatus() == ProjectStatus.DONE) {
                    setText(item.getTitle() + "  ✓");
                    if (!getStyleClass().contains("project-done")) {
                        getStyleClass().add("project-done");
                    }
                } else {
                    setText(item.getTitle());
                }
            }
        };
    }

    private void openProject(Project project) {
        ProjectDetailDialog.show(
                stage(),
                project.getId(),
                projectService,
                taskService,
                scheduleService,
                dailyRefresher::refreshDailyView);
        refresh();
    }

    private static boolean clickedDisclosure(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current.getStyleClass().contains("tree-disclosure-node")
                    || current.getStyleClass().contains("arrow")) {
                return true;
            }
        }
        return false;
    }

    private static TableCell<Task, String> horizonCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Task task = getTableRow().getItem();
                HBox box = new HBox(6);
                box.setAlignment(Pos.CENTER_LEFT);
                box.getChildren().add(new Label(UiIcons.horizonLabel(task)));
                box.getChildren().add(UiIcons.horizonIcon(task));
                setText(null);
                setGraphic(box);
            }
        };
    }

    private static TableCell<Task, String> priorityCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Task task = getTableRow().getItem();
                Priority p = task.getPriority();
                HBox box = new HBox(6);
                box.setAlignment(Pos.CENTER_LEFT);
                box.getChildren().add(new Label(p.name()));
                UiIcons.priorityIcon(p).ifPresent(box.getChildren()::add);
                setText(null);
                setGraphic(box);
            }
        };
    }

    private Map<String, CalendarEvent> eventMap() {
        return scheduleService.listAllEvents().stream()
                .collect(Collectors.toMap(CalendarEvent::getId, e -> e, (a, b) -> a));
    }

    private static String scheduleSummary(Task t) {
        if (t.getHorizon() == Horizon.WEEKLY_SCHEDULE) {
            String days = WeeklyScheduleRrule.displayWeekdays(t.getRrule().orElse(null));
            return days.isEmpty() ? "(no weekdays)" : days;
        }
        return "";
    }

    private Stage stage() {
        return UiSupport.stage(projectTree);
    }
}
