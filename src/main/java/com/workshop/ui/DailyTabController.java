package com.workshop.ui;

import com.calendarfx.model.Calendar;
import com.calendarfx.model.CalendarSource;
import com.calendarfx.model.Entry;
import com.calendarfx.view.DateControl;
import com.calendarfx.view.DayViewBase;
import com.calendarfx.view.DetailedDayView;
import com.workshop.model.CalendarEvent;
import com.workshop.model.DailyAgenda;
import com.workshop.model.RecurringSlot;
import com.workshop.model.Task;
import com.workshop.service.ScheduleConflicts;
import com.workshop.service.ScheduleService;
import com.workshop.service.ServiceException;
import com.workshop.service.TaskService;
import com.workshop.ui.dialog.EventFormDialog;
import com.workshop.ui.dialog.FormDialogSupport;
import com.workshop.ui.dialog.SlotFormDialog;
import com.workshop.ui.dialog.TaskFormDialog;
import com.workshop.ui.support.UiIcons;
import com.workshop.ui.support.UiMenus;
import com.workshop.ui.support.UiProjectColors;
import com.workshop.ui.support.UiSupport;
import com.workshop.ui.support.UiTooltips;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class DailyTabController implements DailyViewRefresher {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final ScheduleService scheduleService;
    private final TaskService taskService;
    private final com.workshop.service.ProjectService projectService;

    private final Calendar slotsCalendar = new Calendar("Weekly template");
    private final Calendar eventsCalendar = new Calendar("Events");
    private Timeline currentTimeMarkerTimeline;

    private static final String PROP_SLOT_ID = "workshop.slotId";
    private static final String PROP_EVENT_ID = "workshop.eventId";

    private enum TaskPage {
        DAILY_BACKLOG("Daily + Backlog"),
        WEEKLY_DEADLINE("Weekly + Deadline"),
        ASSIGNED("Assigned");

        final String label;

        TaskPage(String label) {
            this.label = label;
        }
    }

    @FXML private DatePicker datePicker;
    @FXML private DatePicker workBlockAssignDatePicker;
    @FXML private DetailedDayView detailedDayView;
    @FXML private ListView<Task> taskList;
    @FXML private Label taskPageLabel;
    @FXML private FlowPane workBlockDropPane;
    @FXML private ListView<CalendarEvent> upcomingEventsList;
    @FXML private Label upcomingHeading;
    @FXML private SplitPane homeSplit;

    private TaskPage taskPage = TaskPage.DAILY_BACKLOG;
    private Map<String, List<String>> upcomingConflicts = Map.of();

    public DailyTabController(
            ScheduleService scheduleService,
            TaskService taskService,
            com.workshop.service.ProjectService projectService) {
        this.scheduleService = scheduleService;
        this.taskService = taskService;
        this.projectService = projectService;
    }

    @FXML
    private void initialize() {
        CalendarSource source = new CalendarSource("WorkShop");
        source.getCalendars().addAll(slotsCalendar, eventsCalendar);
        detailedDayView.getCalendarSources().setAll(List.of(source));
        configureDetailedDayView();

        installDragSource(taskList);
        taskList.setCellFactory(
                lv ->
                        new ListCell<>() {
                            @Override
                            protected void updateItem(Task item, boolean empty) {
                                super.updateItem(item, empty);
                                if (empty || item == null) {
                                    setText(null);
                                    setGraphic(null);
                                    setTooltip(null);
                                    setContextMenu(null);
                                    setOnMouseClicked(null);
                                    return;
                                }
                                String when =
                                        taskPage == TaskPage.ASSIGNED
                                                ? item.getAssignedDate()
                                                        .map(d -> " → block on " + d)
                                                        .orElse("")
                                                : "";
                                setText(null);
                                setGraphic(taskCellContent(item, item.getTitle() + when));
                                UiTooltips.setOn(this, UiTooltips.forTask(item, eventMap()));
                                setContextMenu(taskContextMenu(item));
                                setOnMouseClicked(
                                        ev -> {
                                            if (ev.getClickCount() == 2) {
                                                editTask(item);
                                            }
                                        });
                            }
                        });

        LocalDate today = LocalDate.now();
        datePicker.setValue(today);
        datePicker
                .valueProperty()
                .addListener(
                        (obs, oldVal, newVal) -> {
                            if (newVal != null) {
                                onDateChanged(newVal);
                            }
                        });

        setupWorkBlockAssignDatePicker(today);
        taskService.getDailyTasks().addListener((ListChangeListener<Task>) c -> partitionHorizonLists());
        upcomingEventsList.setCellFactory(
                lv ->
                        new ListCell<>() {
                            @Override
                            protected void updateItem(CalendarEvent item, boolean empty) {
                                super.updateItem(item, empty);
                                if (empty || item == null) {
                                    setText(null);
                                    setGraphic(null);
                                    setTooltip(null);
                                    setContextMenu(null);
                                    return;
                                }
                                setContextMenu(upcomingEventContextMenu(item));
                                String line =
                                        item.getEventDate()
                                                + " "
                                                + TIME.format(item.getStartTime())
                                                + "–"
                                                + TIME.format(item.getEndTime())
                                                + "  "
                                                + item.getTitle();
                                List<String> conflicts =
                                        upcomingConflicts.getOrDefault(item.getId(), List.of());
                                if (conflicts.isEmpty()) {
                                    setText(line);
                                    setGraphic(null);
                                    UiTooltips.setOn(this, UiTooltips.forEvent(item));
                                } else {
                                    setText(null);
                                    Label star = new Label("★");
                                    star.getStyleClass().add("conflict-star");
                                    Label text = new Label(line);
                                    HBox row = new HBox(6, star, text);
                                    row.setAlignment(Pos.CENTER_LEFT);
                                    setGraphic(row);
                                    List<String> tip = new ArrayList<>();
                                    tip.add(UiTooltips.forEvent(item));
                                    tip.addAll(conflicts);
                                    UiTooltips.setOn(this, String.join("\n", tip));
                                }
                            }
                        });
        upcomingEventsList.setOnMouseClicked(
                ev -> {
                    if (ev.getClickCount() == 2) {
                        onEditUpcomingEvent();
                    }
                });
        setupEmptyStates();
        onDateChanged(today);
    }

    @Override
    public void refreshDailyView() {
        LocalDate d = datePicker.getValue();
        if (d != null) {
            onDateChanged(d);
        } else {
            refreshUpcomingEvents();
        }
    }

    @FXML
    private void onPrevDay() {
        LocalDate d = datePicker.getValue();
        if (d != null) {
            datePicker.setValue(d.minusDays(1));
        }
    }

    @FXML
    private void onNextDay() {
        LocalDate d = datePicker.getValue();
        if (d != null) {
            datePicker.setValue(d.plusDays(1));
        }
    }

    @FXML
    private void onRefresh() {
        refreshDailyView();
    }

    @FXML
    private void onAddTask() {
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
                                refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create task", ex);
                            }
                        });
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
                                refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update task", ex);
                            }
                        });
    }

    @FXML
    private void onEditUpcomingEvent() {
        CalendarEvent sel = upcomingEventsList.getSelectionModel().getSelectedItem();
        if (sel == null) {
            UiSupport.showError(stage(), "Select an upcoming event", null);
            return;
        }
        editEvent(sel);
    }

    private void editEvent(CalendarEvent sel) {
        List<String> conflicts = scheduleService.findConflictsFor(sel);
        EventFormDialog.show(stage(), sel, ScheduleConflicts.joinDescription(conflicts))
                .ifPresent(
                        ev -> {
                            try {
                                scheduleService.updateEvent(ev);
                                refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update event", ex);
                            }
                        });
    }

    private void deleteEvent(CalendarEvent sel) {
        if (!FormDialogSupport.confirmDelete(
                stage(),
                "Delete event \"" + sel.getTitle() + "\"?",
                "Event-anchored tasks will lose this anchor (deadline cleared until you re-anchor).")) {
            return;
        }
        try {
            scheduleService.deleteEvent(sel.getId());
            refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete event", ex);
        }
    }

    private void deleteTask(Task task) {
        if (!FormDialogSupport.confirmDelete(
                stage(), "Delete task \"" + task.getTitle() + "\"?", "This cannot be undone.")) {
            return;
        }
        try {
            taskService.deleteTask(task.getId());
            refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete task", ex);
        }
    }

    private void editSlot(RecurringSlot slot) {
        SlotFormDialog.show(stage(), slot, scheduleService)
                .ifPresent(
                        save -> {
                            try {
                                SlotFormDialog.apply(scheduleService, slot, save);
                                refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update slot", ex);
                            }
                        });
    }

    private void deleteSlot(RecurringSlot slot) {
        if (!FormDialogSupport.confirmDelete(
                stage(),
                "Delete weekly slot \"" + slot.getTitle() + "\"?",
                "This removes the slot from the weekly template.")) {
            return;
        }
        try {
            scheduleService.deleteSlot(slot.getId());
            refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete slot", ex);
        }
    }

    private ContextMenu upcomingEventContextMenu(CalendarEvent event) {
        return new ContextMenu(
                UiMenus.item("Edit event…", () -> editEvent(event)),
                UiMenus.item("Go to day", () -> datePicker.setValue(event.getEventDate())),
                new SeparatorMenuItem(),
                UiMenus.item("Delete event", () -> deleteEvent(event)));
    }

    @FXML
    private void onGoToEventDay() {
        CalendarEvent sel = upcomingEventsList.getSelectionModel().getSelectedItem();
        if (sel == null) {
            return;
        }
        datePicker.setValue(sel.getEventDate());
    }

    private void completeTask(Task selected) {
        LocalDate d = datePicker.getValue();
        if (selected != null && d != null) {
            try {
                taskService.completeTask(selected.getId(), d);
            } catch (ServiceException ex) {
                UiSupport.showError(stage(), "Could not complete task", ex);
            }
        }
    }

    private void assignTaskToBlock(Task task, RecurringSlot slot, LocalDate assignDate) {
        if (task == null || slot == null || assignDate == null) {
            return;
        }
        try {
            taskService.assignToWorkBlock(task.getId(), slot.getId(), assignDate);
            refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not assign task", ex);
        }
    }

    private void unassignTask(Task task) {
        if (task == null) {
            return;
        }
        try {
            taskService.clearWorkBlockAssignment(task.getId());
            refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not unassign task", ex);
        }
    }

    private ContextMenu taskContextMenu(Task task) {
        MenuItem edit = new MenuItem("Edit task");
        edit.setOnAction(e -> editTask(task));

        MenuItem complete = new MenuItem("Complete");
        complete.setOnAction(e -> completeTask(task));

        Menu assignMenu = new Menu("Assign to work block");
        LocalDate assignDate = workBlockAssignDatePicker.getValue();
        List<RecurringSlot> blocks = workBlocksForAssignDate(assignDate);
        if (assignDate == null || blocks.isEmpty()) {
            MenuItem none = new MenuItem("(no work blocks for assign date)");
            none.setDisable(true);
            assignMenu.getItems().add(none);
        } else {
            for (RecurringSlot slot : blocks) {
                MenuItem mi =
                        new MenuItem(
                                slot.getTitle()
                                        + "  "
                                        + TIME.format(slot.getStartTime())
                                        + "–"
                                        + TIME.format(slot.getEndTime()));
                mi.setOnAction(e -> assignTaskToBlock(task, slot, assignDate));
                assignMenu.getItems().add(mi);
            }
        }

        MenuItem unassign = new MenuItem("Unassign from work block");
        unassign.setDisable(task.getAssignedSlotId().isEmpty());
        unassign.setOnAction(e -> unassignTask(task));

        return new ContextMenu(
                edit,
                complete,
                new SeparatorMenuItem(),
                assignMenu,
                unassign,
                new SeparatorMenuItem(),
                UiMenus.item("Delete task", () -> deleteTask(task)));
    }

    private List<RecurringSlot> workBlocksForAssignDate(LocalDate assignDate) {
        if (assignDate == null) {
            return List.of();
        }
        return scheduleService.getSlotsForDay(assignDate.getDayOfWeek()).stream()
                .filter(RecurringSlot::isWorkBlock)
                .collect(Collectors.toList());
    }

    @FXML
    private void onPrevTaskPage() {
        TaskPage[] pages = TaskPage.values();
        taskPage = pages[(taskPage.ordinal() + pages.length - 1) % pages.length];
        partitionHorizonLists();
    }

    @FXML
    private void onNextTaskPage() {
        TaskPage[] pages = TaskPage.values();
        taskPage = pages[(taskPage.ordinal() + 1) % pages.length];
        partitionHorizonLists();
    }

    private void onDateChanged(LocalDate date) {
        taskService.setActiveDate(date);
        detailedDayView.setDate(date);
        detailedDayView.getDayView().setDate(date);
        refreshCurrentTimeMarker(date);
        scrollDailyViewToNowIfToday(date);
        DailyAgenda agenda = scheduleService.buildDailyAgenda(date);
        fillCalendars(agenda);
        partitionHorizonLists();
        refreshWorkBlockAssignUi();
        refreshUpcomingEvents();
    }

    private void refreshUpcomingEvents() {
        if (upcomingEventsList == null) {
            return;
        }
        List<CalendarEvent> upcoming = scheduleService.listHomeUpcomingEvents();
        upcomingConflicts = scheduleService.findHomeUpcomingConflicts();
        upcomingEventsList.setItems(FXCollections.observableArrayList(upcoming));
        upcomingEventsList.refresh();
        if (upcomingHeading != null) {
            LocalDate end = LocalDate.now().plusDays(ScheduleService.HOME_UPCOMING_EVENTS_DAYS);
            upcomingHeading.setText(
                    LocalDate.now()
                            + " – "
                            + end
                            + " ("
                            + ScheduleService.HOME_UPCOMING_EVENTS_DAYS
                            + " days)");
        }
        if (upcoming.isEmpty()) {
            upcomingEventsList.setPlaceholder(
                    UiSupport.emptyStateLabel(
                            "No events in the next "
                                    + ScheduleService.HOME_UPCOMING_EVENTS_DAYS
                                    + " days."));
        }
    }

    private void partitionHorizonLists() {
        if (taskPageLabel != null) {
            taskPageLabel.setText(taskPage.label);
        }
        List<Task> shown =
                switch (taskPage) {
                    case DAILY_BACKLOG ->
                            taskService.getDailyTasks().stream()
                                    .filter(t -> t.getHorizon().inDailyBacklogList())
                                    .collect(Collectors.toList());
                    case WEEKLY_DEADLINE ->
                            taskService.getDailyTasks().stream()
                                    .filter(t -> t.getHorizon().inWeeklyAnchoredList())
                                    .collect(Collectors.toList());
                    case ASSIGNED -> {
                        LocalDate date = datePicker.getValue() != null ? datePicker.getValue() : LocalDate.now();
                        yield scheduleService.buildDailyAgenda(date).assignedTasks();
                    }
                };
        taskList.setItems(FXCollections.observableArrayList(shown));
        taskList.setPlaceholder(UiSupport.emptyStateLabel(emptyLabelForPage()));
    }

    private String emptyLabelForPage() {
        return switch (taskPage) {
            case DAILY_BACKLOG -> "No Daily or Backlog tasks for this date.";
            case WEEKLY_DEADLINE ->
                    "No weekly backlog, weekly schedule, or deadline tasks for this date.";
            case ASSIGNED -> "No tasks assigned to work blocks today.";
        };
    }

    private void setupWorkBlockAssignDatePicker(LocalDate today) {
        LocalDate last = today.plusDays(TaskService.WORK_BLOCK_ASSIGN_WINDOW_DAYS);
        workBlockAssignDatePicker.setValue(today);
        workBlockAssignDatePicker.setDayCellFactory(
                picker ->
                        new DateCell() {
                            @Override
                            public void updateItem(LocalDate item, boolean empty) {
                                super.updateItem(item, empty);
                                if (empty || item == null) {
                                    return;
                                }
                                if (item.isBefore(today) || item.isAfter(last)) {
                                    setDisable(true);
                                    setStyle("-fx-opacity: 0.35;");
                                }
                            }
                        });
        workBlockAssignDatePicker
                .valueProperty()
                .addListener(
                        (obs, oldVal, newVal) -> {
                            if (newVal != null) {
                                refreshWorkBlockAssignUi();
                            }
                        });
        datePicker
                .valueProperty()
                .addListener(
                        (obs, oldVal, newVal) -> {
                            if (newVal == null) {
                                return;
                            }
                            LocalDate min = LocalDate.now();
                            LocalDate max = min.plusDays(TaskService.WORK_BLOCK_ASSIGN_WINDOW_DAYS);
                            if (!newVal.isBefore(min) && !newVal.isAfter(max)) {
                                workBlockAssignDatePicker.setValue(newVal);
                            }
                        });
    }

    private void refreshWorkBlockAssignUi() {
        LocalDate assignDate = workBlockAssignDatePicker.getValue();
        if (assignDate == null) {
            return;
        }
        List<RecurringSlot> blocks = workBlocksForAssignDate(assignDate);

        workBlockDropPane.getChildren().clear();
        if (blocks.isEmpty()) {
            workBlockDropPane
                    .getChildren()
                    .add(
                            UiSupport.emptyStateLabel(
                                    "No work blocks for "
                                            + assignDate.getDayOfWeek()
                                            + " in the weekly template."));
            return;
        }
        for (RecurringSlot slot : blocks) {
            Button b =
                    new Button(
                            slot.getTitle()
                                    + "\n"
                                    + TIME.format(slot.getStartTime())
                                    + "–"
                                    + TIME.format(slot.getEndTime()));
            b.getStyleClass().add("work-block-drop-target");
            b.setUserData(slot.getId());
            b.setOnDragOver(
                    ev -> {
                        if (ev.getGestureSource() != b && ev.getDragboard().hasString()) {
                            ev.acceptTransferModes(TransferMode.COPY);
                        }
                        ev.consume();
                    });
            b.setOnDragDropped(
                    ev -> {
                        Dragboard db = ev.getDragboard();
                        boolean success = false;
                        if (db.hasString()) {
                            String taskId = db.getString();
                            try {
                                taskService.assignToWorkBlock(taskId, slot.getId(), assignDate);
                                refreshDailyView();
                                success = true;
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not assign task", ex);
                            }
                        }
                        ev.setDropCompleted(success);
                        ev.consume();
                    });
            workBlockDropPane.getChildren().add(b);
        }
    }

    private void installDragSource(ListView<Task> lv) {
        lv.setCellFactory(
                c ->
                        new ListCell<>() {
                            {
                                setOnDragDetected(
                                        ev -> {
                                            Task t = getItem();
                                            if (t == null || isEmpty()) {
                                                return;
                                            }
                                            Dragboard db = startDragAndDrop(TransferMode.COPY);
                                            ClipboardContent cc = new ClipboardContent();
                                            cc.putString(t.getId());
                                            db.setContent(cc);
                                            ev.consume();
                                        });
                            }

                            @Override
                            protected void updateItem(Task item, boolean empty) {
                                super.updateItem(item, empty);
                                if (empty || item == null) {
                                    setText(null);
                                    setGraphic(null);
                                    setTooltip(null);
                                    setContextMenu(null);
                                    return;
                                }
                                setText(null);
                                setGraphic(taskCellContent(item, item.getTitle()));
                                UiTooltips.setOn(this, UiTooltips.forTask(item, eventMap()));
                                setContextMenu(taskContextMenu(item));
                            }
                        });
    }

    private Map<String, CalendarEvent> eventMap() {
        return scheduleService.listAllEvents().stream()
                .collect(Collectors.toMap(CalendarEvent::getId, e -> e, (a, b) -> a));
    }

    private HBox taskCellContent(Task item, String titleText) {
        HBox row = new HBox(6);
        row.setAlignment(Pos.CENTER_LEFT);
        projectService
                .rootColor(item.getProjectId().orElse(null))
                .ifPresent(color -> row.getChildren().add(UiProjectColors.bar(color)));
        Label title = new Label(titleText);
        row.getChildren().add(title);
        row.getChildren().add(UiIcons.taskTrailingIcons(item));
        return row;
    }

    private void configureDetailedDayView() {
        slotsCalendar.setReadOnly(true);
        eventsCalendar.setReadOnly(true);

        detailedDayView.setEnableCurrentTimeMarker(true);
        detailedDayView.setEnableCurrentTimeCircle(true);
        detailedDayView.setStartTime(LocalTime.of(6, 0));
        detailedDayView.setEndTime(LocalTime.of(22, 0));
        detailedDayView.setEarlyLateHoursStrategy(DayViewBase.EarlyLateHoursStrategy.HIDE);
        detailedDayView.setHoursLayoutStrategy(DayViewBase.HoursLayoutStrategy.FIXED_HOUR_COUNT);
        detailedDayView.setVisibleHours(14);
        detailedDayView.setMinHeight(420);
        detailedDayView.setShowDetailsUponEntryCreation(false);
        detailedDayView.setEntryFactory(param -> null);
        detailedDayView.setEntryEditPolicy(param -> false);
        detailedDayView.setContextMenuCallback(param -> dayBackgroundContextMenu());
        detailedDayView.setEntryContextMenuCallback(this::entryContextMenu);
        detailedDayView.setEntryDetailsPopOverContentCallback(this::entryDetailsPopover);

        var dayView = detailedDayView.getDayView();
        dayView.setStartTime(LocalTime.of(6, 0));
        dayView.setEndTime(LocalTime.of(22, 0));
        dayView.setEarlyLateHoursStrategy(DayViewBase.EarlyLateHoursStrategy.HIDE);
        dayView.setHoursLayoutStrategy(DayViewBase.HoursLayoutStrategy.FIXED_HOUR_COUNT);
        dayView.setVisibleHours(14);
        dayView.setEnableCurrentTimeMarker(true);
        dayView.setEnableCurrentTimeCircle(true);

        var timeScale = detailedDayView.getTimeScaleView();
        timeScale.setStartTime(LocalTime.of(6, 0));
        timeScale.setEndTime(LocalTime.of(22, 0));
        timeScale.setEarlyLateHoursStrategy(DayViewBase.EarlyLateHoursStrategy.HIDE);
        timeScale.setHoursLayoutStrategy(DayViewBase.HoursLayoutStrategy.FIXED_HOUR_COUNT);
        timeScale.setVisibleHours(14);

        refreshCurrentTimeMarker(LocalDate.now());
        currentTimeMarkerTimeline =
                new Timeline(
                        new KeyFrame(
                                Duration.seconds(15),
                                e -> {
                                    LocalDate view = datePicker.getValue();
                                    refreshCurrentTimeMarker(view != null ? view : LocalDate.now());
                                }));
        currentTimeMarkerTimeline.setCycleCount(Timeline.INDEFINITE);
        currentTimeMarkerTimeline.play();
    }

    /** CalendarFX default menus expose week/month and “add event” that are not wired to WorkShop. */
    private static ContextMenu dayBackgroundContextMenu() {
        return new ContextMenu();
    }

    private ContextMenu entryContextMenu(DateControl.EntryContextMenuParameter param) {
        Entry<?> entry = param.getEntry();
        ContextMenu menu = new ContextMenu();
        if (entry.getProperties().get(PROP_EVENT_ID) instanceof String eventId) {
            MenuItem edit = new MenuItem("Edit event…");
            edit.setOnAction(e -> editEventById(eventId));
            menu.getItems().add(edit);
            findEvent(eventId)
                    .ifPresent(ev -> menu.getItems().add(UiMenus.item("Delete event", () -> deleteEvent(ev))));
        } else if (entry.getProperties().get(PROP_SLOT_ID) instanceof String slotId) {
            findSlot(slotId)
                    .ifPresent(
                            slot ->
                                    menu.getItems()
                                            .addAll(
                                                    UiMenus.item("Edit slot…", () -> editSlot(slot)),
                                                    UiMenus.item("Delete slot", () -> deleteSlot(slot))));
        }
        if (!menu.getItems().isEmpty()) {
            menu.getItems().add(new SeparatorMenuItem());
        }
        MenuItem close = new MenuItem("Close");
        close.setOnAction(e -> menu.hide());
        menu.getItems().add(close);
        return menu;
    }

    private VBox entryDetailsPopover(DateControl.EntryDetailsPopOverContentParameter param) {
        Entry<?> entry = param.getEntry();
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setPrefWidth(280);

        Label title = new Label(entry.getTitle());
        title.getStyleClass().add("section-label");
        title.setWrapText(true);

        Label when =
                new Label(
                        entry.getStartDate()
                                + "  "
                                + TIME.format(entry.getStartTime())
                                + "–"
                                + TIME.format(entry.getEndTime()));

        box.getChildren().addAll(title, when);

        if (entry.getProperties().get(PROP_EVENT_ID) instanceof String eventId) {
            Label kind = new Label("One-off event (does not repeat)");
            kind.setWrapText(true);
            box.getChildren().add(kind);
            findEvent(eventId)
                    .flatMap(CalendarEvent::getNotes)
                    .map(String::strip)
                    .filter(n -> !n.isEmpty())
                    .ifPresent(
                            n -> {
                                Label notes = new Label(n);
                                notes.setWrapText(true);
                                box.getChildren().add(notes);
                            });
            Button edit = new Button("Edit event…");
            edit.setOnAction(
                    e -> {
                        param.getPopOver().hide();
                        editEventById(eventId);
                    });
            box.getChildren().add(edit);
        } else if (entry.getProperties().get(PROP_SLOT_ID) instanceof String) {
            Label kind =
                    new Label(
                            "Weekly template slot — repeats by weekday on the Schedule tab."
                                    + " Recurrence is not edited here.");
            kind.setWrapText(true);
            box.getChildren().add(kind);
            if (entry.getLocation() != null && !entry.getLocation().isBlank()) {
                Label loc = new Label(entry.getLocation());
                loc.setWrapText(true);
                box.getChildren().add(loc);
            }
        }

        return box;
    }

    private java.util.Optional<RecurringSlot> findSlot(String slotId) {
        return scheduleService.listAllSlots().stream()
                .filter(s -> s.getId().equals(slotId))
                .findFirst();
    }

    private java.util.Optional<CalendarEvent> findEvent(String eventId) {
        return scheduleService.listAllEvents().stream()
                .filter(e -> e.getId().equals(eventId))
                .findFirst();
    }

    private void editEventById(String eventId) {
        findEvent(eventId)
                .ifPresentOrElse(
                        sel -> {
                            List<String> conflicts = scheduleService.findConflictsFor(sel);
                            EventFormDialog.show(
                                            stage(),
                                            sel,
                                            ScheduleConflicts.joinDescription(conflicts))
                                    .ifPresent(
                                            ev -> {
                                                try {
                                                    scheduleService.updateEvent(ev);
                                                    refreshDailyView();
                                                } catch (ServiceException ex) {
                                                    UiSupport.showError(
                                                            stage(), "Could not update event", ex);
                                                }
                                            });
                        },
                        () ->
                                UiSupport.showError(
                                        stage(), "Event not found (refresh and try again)", null));
    }

    private void refreshCurrentTimeMarker(LocalDate viewDate) {
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        detailedDayView.setToday(today);
        detailedDayView.setTime(now);
        var dayView = detailedDayView.getDayView();
        dayView.setToday(today);
        dayView.setTime(now);
        detailedDayView.getTimeScaleView().setToday(today);
        detailedDayView.getTimeScaleView().setTime(now);
        dayView.requestLayout();
    }

    private void scrollDailyViewToNowIfToday(LocalDate viewDate) {
        if (viewDate == null || !viewDate.equals(LocalDate.now())) {
            return;
        }
        ZonedDateTime znow = ZonedDateTime.now(ZoneId.systemDefault());
        detailedDayView.setScrollTime(znow);
        detailedDayView.getDayView().setScrollTime(znow);
    }

    private void fillCalendars(DailyAgenda agenda) {
        slotsCalendar.clear();
        eventsCalendar.clear();
        LocalDate d = agenda.date();
        Map<String, List<Task>> tasksBySlot =
                agenda.assignedTasks().stream()
                        .filter(t -> t.getAssignedSlotId().isPresent())
                        .collect(Collectors.groupingBy(t -> t.getAssignedSlotId().get()));
        for (RecurringSlot slot : agenda.recurringSlots()) {
            String title = slot.getTitle();
            List<Task> onBlock = tasksBySlot.get(slot.getId());
            if (onBlock != null && !onBlock.isEmpty()) {
                String names =
                        onBlock.stream().map(Task::getTitle).collect(Collectors.joining(", "));
                title = title + " · " + names;
            }
            Entry<?> entry = new Entry<>(title);
            entry.setInterval(d, slot.getStartTime(), d, slot.getEndTime());
            entry.getProperties().put(PROP_SLOT_ID, slot.getId());
            if (slot.isWorkBlock()) {
                entry.getStyleClass().add("work-block");
            }
            if (onBlock != null && !onBlock.isEmpty()) {
                entry.getStyleClass().add("work-block-assigned");
                List<String> titles = onBlock.stream().map(Task::getTitle).toList();
                entry.setLocation(UiTooltips.forWorkBlock(slot, d, titles));
            } else if (slot.isWorkBlock()) {
                entry.setLocation(UiTooltips.forWorkBlock(slot, d, List.of()));
            }
            slotsCalendar.addEntry(entry);
        }
        for (CalendarEvent ev : agenda.idiosyncraticEvents()) {
            Entry<?> entry = new Entry<>(ev.getTitle());
            entry.setInterval(ev.getEventDate(), ev.getStartTime(), ev.getEventDate(), ev.getEndTime());
            entry.getProperties().put(PROP_EVENT_ID, ev.getId());
            entry.setLocation(UiTooltips.forEvent(ev));
            eventsCalendar.addEntry(entry);
        }
    }

    private void setupEmptyStates() {
        taskList.setPlaceholder(UiSupport.emptyStateLabel(emptyLabelForPage()));
        if (upcomingEventsList != null) {
            upcomingEventsList.setPlaceholder(
                    UiSupport.emptyStateLabel(
                            "No events in the next "
                                    + ScheduleService.HOME_UPCOMING_EVENTS_DAYS
                                    + " days."));
        }
    }

    private Stage stage() {
        return UiSupport.stage(datePicker);
    }
}
