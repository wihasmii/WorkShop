package com.nexus.ui;

import com.calendarfx.model.Calendar;
import com.calendarfx.model.CalendarSource;
import com.calendarfx.model.Entry;
import com.calendarfx.view.DateControl;
import com.calendarfx.view.DayViewBase;
import com.calendarfx.view.DetailedDayView;
import com.nexus.model.CalendarEvent;
import com.nexus.model.DailyAgenda;
import com.nexus.model.RecurringSlot;
import com.nexus.model.Task;
import com.nexus.service.ScheduleService;
import com.nexus.service.ServiceException;
import com.nexus.service.TaskService;
import com.nexus.ui.dialog.EventFormDialog;
import com.nexus.ui.dialog.TaskFormDialog;
import com.nexus.ui.support.UiIcons;
import com.nexus.ui.support.UiProjectColors;
import com.nexus.ui.support.UiSupport;
import com.nexus.ui.support.UiTooltips;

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
import javafx.scene.control.TitledPane;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class DailyTabController implements DailyViewRefresher {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final ScheduleService scheduleService;
    private final TaskService taskService;
    private final com.nexus.service.ProjectService projectService;

    private final Calendar slotsCalendar = new Calendar("Weekly template");
    private final Calendar eventsCalendar = new Calendar("Events");
    private Timeline currentTimeMarkerTimeline;

    private static final String PROP_SLOT_ID = "nexus.slotId";
    private static final String PROP_EVENT_ID = "nexus.eventId";

    @FXML private DatePicker datePicker;
    @FXML private DatePicker workBlockAssignDatePicker;
    @FXML private DetailedDayView detailedDayView;
    @FXML private ListView<Task> dueListDailyBacklog;
    @FXML private ListView<Task> dueListWeeklyAnchored;
    @FXML private ListView<Task> assignedList;
    @FXML private FlowPane workBlockDropPane;
    @FXML private ListView<CalendarEvent> upcomingEventsList;
    @FXML private Label upcomingHeading;
    @FXML private TitledPane upcomingPane;
    @FXML private SplitPane homeSplit;

    public DailyTabController(
            ScheduleService scheduleService,
            TaskService taskService,
            com.nexus.service.ProjectService projectService) {
        this.scheduleService = scheduleService;
        this.taskService = taskService;
        this.projectService = projectService;
    }

    @FXML
    private void initialize() {
        CalendarSource source = new CalendarSource("Nexus");
        source.getCalendars().addAll(slotsCalendar, eventsCalendar);
        detailedDayView.getCalendarSources().setAll(List.of(source));
        configureDetailedDayView();

        installDragSource(dueListDailyBacklog);
        installDragSource(dueListWeeklyAnchored);
        assignedList.setCellFactory(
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
                                    return;
                                }
                                String when =
                                        item.getAssignedDate()
                                                .map(d -> " → block on " + d)
                                                .orElse("");
                                setText(null);
                                setGraphic(taskCellContent(item, item.getTitle() + when));
                                UiTooltips.setOn(this, UiTooltips.forTask(item, eventMap()));
                                setContextMenu(taskContextMenu(item));
                            }
                        });
        dueListDailyBacklog
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b != null) {
                                dueListWeeklyAnchored.getSelectionModel().clearSelection();
                                assignedList.getSelectionModel().clearSelection();
                            }
                        });
        dueListWeeklyAnchored
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b != null) {
                                dueListDailyBacklog.getSelectionModel().clearSelection();
                                assignedList.getSelectionModel().clearSelection();
                            }
                        });
        assignedList
                .getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, b) -> {
                            if (b != null) {
                                dueListDailyBacklog.getSelectionModel().clearSelection();
                                dueListWeeklyAnchored.getSelectionModel().clearSelection();
                            }
                        });

        if (upcomingPane != null) {
            upcomingPane.setText("Upcoming events");
        }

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
                                    setTooltip(null);
                                    return;
                                }
                                setText(
                                        item.getEventDate()
                                                + " "
                                                + TIME.format(item.getStartTime())
                                                + "–"
                                                + TIME.format(item.getEndTime())
                                                + "  "
                                                + item.getTitle());
                                UiTooltips.setOn(this, UiTooltips.forEvent(item));
                            }
                        });
        upcomingEventsList.setOnMouseClicked(
                ev -> {
                    if (ev.getClickCount() == 2) {
                        onGoToEventDay();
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
        TaskFormDialog.show(stage(), null, scheduleService.listEventsForAnchorPicker(null), projectService.listAll())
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
        TaskFormDialog.show(stage(), sel, scheduleService.listEventsForAnchorPicker(anchorId), projectService.listAll())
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
        EventFormDialog.show(stage(), sel)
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

        return new ContextMenu(edit, complete, new SeparatorMenuItem(), assignMenu, unassign);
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
    private void onMoveDailyBacklogUp() {
        moveSelectedInMergedList(dueListDailyBacklog, -1);
    }

    @FXML
    private void onMoveDailyBacklogDown() {
        moveSelectedInMergedList(dueListDailyBacklog, 1);
    }

    @FXML
    private void onMoveWeeklyAnchoredUp() {
        moveSelectedInMergedList(dueListWeeklyAnchored, -1);
    }

    @FXML
    private void onMoveWeeklyAnchoredDown() {
        moveSelectedInMergedList(dueListWeeklyAnchored, 1);
    }

    private void moveSelectedInMergedList(ListView<Task> lv, int delta) {
        Task t = lv.getSelectionModel().getSelectedItem();
        if (t == null) {
            return;
        }
        try {
            taskService.moveWithinHorizon(t.getHorizon(), t, delta);
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not reorder", ex);
        }
    }

    private void onDateChanged(LocalDate date) {
        taskService.setActiveDate(date);
        detailedDayView.setDate(date);
        detailedDayView.getDayView().setDate(date);
        refreshCurrentTimeMarker(date);
        scrollDailyViewToNowIfToday(date);
        DailyAgenda agenda = scheduleService.buildDailyAgenda(date);
        fillCalendars(agenda);
        assignedList.setItems(FXCollections.observableArrayList(agenda.assignedTasks()));
        partitionHorizonLists();
        refreshWorkBlockAssignUi();
        refreshUpcomingEvents();
    }

    private void refreshUpcomingEvents() {
        if (upcomingEventsList == null) {
            return;
        }
        List<CalendarEvent> upcoming = scheduleService.listHomeUpcomingEvents();
        upcomingEventsList.setItems(FXCollections.observableArrayList(upcoming));
        if (upcomingHeading != null) {
            LocalDate end = LocalDate.now().plusDays(ScheduleService.HOME_UPCOMING_EVENTS_DAYS);
            upcomingHeading.setText(
                    "Upcoming events "
                            + LocalDate.now()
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
        List<Task> tasks = taskService.getDailyTasks();
        dueListDailyBacklog.setItems(
                FXCollections.observableArrayList(
                        tasks.stream()
                                .filter(t -> t.getHorizon().inDailyBacklogList())
                                .collect(Collectors.toList())));
        dueListWeeklyAnchored.setItems(
                FXCollections.observableArrayList(
                        tasks.stream()
                                .filter(t -> t.getHorizon().inWeeklyAnchoredList())
                                .collect(Collectors.toList())));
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

    /** CalendarFX default menus expose week/month and “add event” that are not wired to Nexus. */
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
        } else if (entry.getProperties().get(PROP_SLOT_ID) instanceof String) {
            MenuItem info = new MenuItem("Weekly template slot (edit on Schedule tab)");
            info.setDisable(true);
            menu.getItems().add(info);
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

    private java.util.Optional<CalendarEvent> findEvent(String eventId) {
        return scheduleService.listAllEvents().stream()
                .filter(e -> e.getId().equals(eventId))
                .findFirst();
    }

    private void editEventById(String eventId) {
        findEvent(eventId)
                .ifPresentOrElse(
                        sel ->
                                EventFormDialog.show(stage(), sel)
                                        .ifPresent(
                                                ev -> {
                                                    try {
                                                        scheduleService.updateEvent(ev);
                                                        refreshDailyView();
                                                    } catch (ServiceException ex) {
                                                        UiSupport.showError(
                                                                stage(), "Could not update event", ex);
                                                    }
                                                }),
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
        dueListDailyBacklog.setPlaceholder(
                UiSupport.emptyStateLabel("No Daily or Backlog tasks for this date."));
        dueListWeeklyAnchored.setPlaceholder(
                UiSupport.emptyStateLabel(
                        "No weekly backlog, weekly schedule, or event-anchored tasks for this date."));
        assignedList.setPlaceholder(
                UiSupport.emptyStateLabel("No tasks assigned to work blocks today."));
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
