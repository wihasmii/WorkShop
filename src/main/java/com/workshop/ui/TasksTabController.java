package com.workshop.ui;

import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.service.ScheduleService;
import com.workshop.service.ServiceException;
import com.workshop.service.TaskService;
import com.workshop.service.WeeklyScheduleRrule;
import com.workshop.ui.dialog.FormDialogSupport;
import com.workshop.ui.dialog.TaskFormDialog;
import com.workshop.ui.support.UiIcons;
import com.workshop.ui.support.UiSupport;
import com.workshop.ui.support.UiTooltips;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

import com.workshop.model.CalendarEvent;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class TasksTabController {

    private final ScheduleService scheduleService;
    private final TaskService taskService;
    private final com.workshop.service.ProjectService projectService;

    private DailyViewRefresher dailyRefresher = () -> {};

    @FXML private TableView<Task> taskTable;
    @FXML private TableColumn<Task, String> taskTitleColumn;
    @FXML private TableColumn<Task, String> taskHorizonColumn;
    @FXML private TableColumn<Task, String> taskPriorityColumn;
    @FXML private TableColumn<Task, String> taskRruleColumn;

    @FXML private TableView<Task> recentTable;
    @FXML private TableColumn<Task, String> recentTitleColumn;
    @FXML private TableColumn<Task, String> recentHorizonColumn;
    @FXML private TableColumn<Task, String> recentCompletedColumn;

    public TasksTabController(
            ScheduleService scheduleService,
            TaskService taskService,
            com.workshop.service.ProjectService projectService) {
        this.scheduleService = scheduleService;
        this.taskService = taskService;
        this.projectService = projectService;
    }

    public void setDailyRefresher(DailyViewRefresher dailyRefresher) {
        this.dailyRefresher = dailyRefresher != null ? dailyRefresher : () -> {};
    }

    @FXML
    private void initialize() {
        taskTitleColumn.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getTitle()));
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

        taskTable.setRowFactory(
                tv -> {
                    TableRow<Task> row = new TableRow<>();
                    row.itemProperty()
                            .addListener(
                                    (o, a, b) -> {
                                        if (b == null) {
                                            row.setTooltip(null);
                                        } else {
                                            UiTooltips.setOn(
                                                    row, UiTooltips.forTask(b, eventMap()));
                                        }
                                    });
                    return row;
                });
        recentTable.setRowFactory(
                tv -> {
                    TableRow<Task> row = new TableRow<>();
                    row.itemProperty()
                            .addListener(
                                    (o, a, b) -> {
                                        if (b == null) {
                                            row.setTooltip(null);
                                        } else {
                                            UiTooltips.setOn(
                                                    row, UiTooltips.forTask(b, eventMap()));
                                        }
                                    });
                    return row;
                });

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
        Task sel = taskTable.getSelectionModel().getSelectedItem();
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
        Task sel = selectedTask();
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
        refreshTaskTables();
    }

    private Task selectedTask() {
        Task fromCatalog = taskTable.getSelectionModel().getSelectedItem();
        if (fromCatalog != null) {
            return fromCatalog;
        }
        return recentTable.getSelectionModel().getSelectedItem();
    }

    private void refreshTaskTables() {
        List<Task> catalog = taskService.listCatalogTasks();
        taskTable.setItems(FXCollections.observableArrayList(catalog));
        if (catalog.isEmpty()) {
            taskTable.setPlaceholder(UiSupport.emptyStateLabel("No open tasks. Click Add task."));
        }

        List<Task> recent = taskService.listRecentlyCompleted();
        recentTable.setItems(FXCollections.observableArrayList(recent));
        if (recent.isEmpty()) {
            recentTable.setPlaceholder(
                    UiSupport.emptyStateLabel("No completed backlog or event-anchored tasks yet."));
        }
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
        return UiSupport.stage(taskTable);
    }
}
