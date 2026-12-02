package com.workshop.ui;

import com.workshop.model.CalendarEvent;
import com.workshop.model.RecurringSlot;
import com.workshop.model.Task;
import com.workshop.service.ScheduleConflicts;
import com.workshop.service.ScheduleService;
import com.workshop.service.ServiceException;
import com.workshop.service.TaskService;
import com.workshop.ui.dialog.EventFormDialog;
import com.workshop.ui.dialog.FormDialogSupport;
import com.workshop.ui.dialog.SlotFormDialog;
import com.workshop.ui.support.UiMenus;
import com.workshop.ui.support.UiSupport;
import com.workshop.ui.support.UiTooltips;

import javafx.animation.PauseTransition;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Combined Events + Weekly template tab (v2.1 #4). */
public final class ScheduleTabController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter MONTH_HEADING = DateTimeFormatter.ofPattern("MMMM yyyy");
    private static final int WEEK_GRID_START_HOUR = 6;
    private static final int WEEK_GRID_END_HOUR = 22;
    private static final double WEEK_HEADER_HEIGHT = 28;
    private static final double WEEK_RULER_WIDTH = 52;
    private static final double DEFAULT_PX_PER_MINUTE = 0.52;
    private static final double DEFAULT_COLUMN_WIDTH = 108;

    private final ScheduleService scheduleService;
    private final TaskService taskService;

    private DailyViewRefresher dailyRefresher = () -> {};

    private RecurringSlot selectedWeeklySlot;
    private YearMonth eventViewMonth = YearMonth.now();
    private LocalDate eventSelectedDate = LocalDate.now();
    /** 0 = this ISO week, 1 = next. */
    private int weekOffset;
    private double lastWeekLayoutW = -1;
    private double lastWeekLayoutH = -1;
    private boolean weekStripRefreshing;
    /** True when refresh was queued only for a size change (may skip if size stable). */
    private boolean weekRelayoutOnly;
    private final PauseTransition weekRelayoutDebounce =
            new PauseTransition(Duration.millis(80));

    @FXML private ToggleButton weekModeButton;
    @FXML private ToggleButton monthModeButton;
    @FXML private ToggleButton thisWeekButton;
    @FXML private ToggleButton nextWeekButton;
    @FXML private HBox weekControls;
    @FXML private HBox monthControls;
    @FXML private HBox slotControls;
    @FXML private Label weekRangeLabel;
    @FXML private Label weeklySelectionLabel;
    @FXML private ScrollPane weeklyScroll;
    @FXML private VBox monthPane;
    @FXML private GridPane eventMonthGrid;
    @FXML private Label eventMonthLabel;
    @FXML private Label eventListHeading;
    @FXML private TableView<CalendarEvent> eventTable;
    @FXML private TableColumn<CalendarEvent, String> eventTitleColumn;
    @FXML private TableColumn<CalendarEvent, String> eventDateColumn;
    @FXML private TableColumn<CalendarEvent, String> eventStartColumn;
    @FXML private TableColumn<CalendarEvent, String> eventEndColumn;

    public ScheduleTabController(ScheduleService scheduleService, TaskService taskService) {
        this.scheduleService = scheduleService;
        this.taskService = taskService;
    }

    public void setDailyRefresher(DailyViewRefresher dailyRefresher) {
        this.dailyRefresher = dailyRefresher != null ? dailyRefresher : () -> {};
    }

    @FXML
    private void initialize() {
        eventTitleColumn.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getTitle()));
        eventDateColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(cd.getValue().getEventDate().toString()));
        eventStartColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(TIME.format(cd.getValue().getStartTime())));
        eventEndColumn.setCellValueFactory(
                cd -> new SimpleStringProperty(TIME.format(cd.getValue().getEndTime())));

        eventTable.setRowFactory(
                tv -> {
                    TableRow<CalendarEvent> row = new TableRow<>();
                    row.itemProperty()
                            .addListener(
                                    (o, a, b) -> {
                                        if (b == null) {
                                            row.setTooltip(null);
                                            row.setContextMenu(null);
                                        } else {
                                            UiTooltips.setOn(row, UiTooltips.forEvent(b));
                                            row.setContextMenu(eventContextMenu(b));
                                        }
                                    });
                    row.setOnMouseClicked(
                            ev -> {
                                if (ev.getButton() == MouseButton.PRIMARY
                                        && ev.getClickCount() == 2
                                        && row.getItem() != null) {
                                    editEvent(row.getItem());
                                }
                            });
                    return row;
                });

        weekModeButton.selectedProperty().addListener((o, a, selected) -> {
            if (Boolean.TRUE.equals(selected)) {
                showWeekMode();
            }
        });
        monthModeButton.selectedProperty().addListener((o, a, selected) -> {
            if (Boolean.TRUE.equals(selected)) {
                showMonthMode();
            }
        });
        thisWeekButton.selectedProperty().addListener((o, a, selected) -> {
            if (Boolean.TRUE.equals(selected)) {
                weekOffset = 0;
                refreshWeekStrip();
            }
        });
        nextWeekButton.selectedProperty().addListener((o, a, selected) -> {
            if (Boolean.TRUE.equals(selected)) {
                weekOffset = 1;
                refreshWeekStrip();
            }
        });

        // Size from ScrollPane control bounds (stable). Avoid viewportBounds + fitToWidth:
        // scrollbar show/hide changes the viewport and caused rebuild flicker / blank grids.
        weeklyScroll.setFitToWidth(false);
        weeklyScroll.setFitToHeight(false);
        weeklyScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        weeklyScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        weekRelayoutDebounce.setOnFinished(
                e -> {
                    weekRelayoutOnly = true;
                    refreshWeekStrip();
                });
        weeklyScroll
                .widthProperty()
                .addListener((o, a, b) -> scheduleWeekStripRelayout());
        weeklyScroll
                .heightProperty()
                .addListener((o, a, b) -> scheduleWeekStripRelayout());

        showWeekMode();
        refresh();
    }

    private void scheduleWeekStripRelayout() {
        if (!weekModeButton.isSelected() || weekStripRefreshing) {
            return;
        }
        weekRelayoutDebounce.playFromStart();
    }

    public void refresh() {
        refreshEventsList();
        if (weekModeButton.isSelected()) {
            refreshWeekStrip();
        } else {
            refreshMonthView();
        }
    }

    private void showWeekMode() {
        weeklyScroll.setVisible(true);
        weeklyScroll.setManaged(true);
        monthPane.setVisible(false);
        monthPane.setManaged(false);
        weekControls.setVisible(true);
        weekControls.setManaged(true);
        monthControls.setVisible(false);
        monthControls.setManaged(false);
        slotControls.setVisible(true);
        slotControls.setManaged(true);
        refreshWeekStrip();
    }

    private void showMonthMode() {
        weeklyScroll.setVisible(false);
        weeklyScroll.setManaged(false);
        monthPane.setVisible(true);
        monthPane.setManaged(true);
        weekControls.setVisible(false);
        weekControls.setManaged(false);
        monthControls.setVisible(true);
        monthControls.setManaged(true);
        slotControls.setVisible(false);
        slotControls.setManaged(false);
        refreshMonthView();
    }

    private LocalDate weekStart() {
        return LocalDate.now()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .plusWeeks(weekOffset);
    }

    private void refreshWeekStrip() {
        if (weekStripRefreshing) {
            return;
        }
        weekStripRefreshing = true;
        boolean resizeOnly = weekRelayoutOnly;
        weekRelayoutOnly = false;
        try {
            LocalDate start = weekStart();
            LocalDate end = start.plusDays(6);
            if (weekRangeLabel != null) {
                weekRangeLabel.setText(start + " – " + end);
            }
            List<RecurringSlot> slots = scheduleService.listAllSlots();
            List<CalendarEvent> weekEvents = scheduleService.listEventsBetween(start, end);
            if (slots.isEmpty() && weekEvents.isEmpty() && weeklySelectionLabel != null) {
                selectedWeeklySlot = null;
                weeklySelectionLabel.setText("No weekly slots — click Add slot.");
            }
            if (selectedWeeklySlot != null) {
                selectedWeeklySlot =
                        slots.stream()
                                .filter(s -> s.getId().equals(selectedWeeklySlot.getId()))
                                .findFirst()
                                .orElse(null);
            }
            double availW = weekStripWidth();
            double availH = weekStripHeight();
            boolean sizeUnchanged =
                    Math.abs(availW - lastWeekLayoutW) < 1 && Math.abs(availH - lastWeekLayoutH) < 1;
            if (resizeOnly && sizeUnchanged && weeklyScroll.getContent() instanceof HBox) {
                return;
            }
            lastWeekLayoutW = availW;
            lastWeekLayoutH = availH;
            Pane grid = buildWeeklyGrid(slots, weekEvents, start, availW, availH);
            weeklyScroll.setContent(grid);
            if (selectedWeeklySlot != null) {
                selectWeeklySlot(selectedWeeklySlot);
            } else {
                updateWeeklySelectionLabel();
            }
        } finally {
            weekStripRefreshing = false;
        }
    }

    /** Prefer ScrollPane size so scrollbar policy cannot feed back into layout. */
    private double weekStripWidth() {
        double w = weeklyScroll.getWidth();
        if (w <= 0 && weeklyScroll.getParent() instanceof Region parent) {
            w = parent.getWidth();
        }
        return Math.max(280, w > 1 ? w : 800);
    }

    private double weekStripHeight() {
        double h = weeklyScroll.getHeight();
        if (h <= 0 && weeklyScroll.getParent() instanceof Region parent) {
            h = parent.getHeight();
        }
        return Math.max(200, h > 1 ? h : 480);
    }

    @FXML
    private void onSlotAdd() {
        SlotFormDialog.show(stage(), null, scheduleService)
                .ifPresent(
                        save -> {
                            try {
                                SlotFormDialog.apply(scheduleService, null, save);
                                refreshWeekStrip();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create slot", ex);
                            }
                        });
    }

    @FXML
    private void onSlotEdit() {
        editSlot(selectedWeeklySlot);
    }

    private void editSlot(RecurringSlot sel) {
        if (sel == null) {
            return;
        }
        SlotFormDialog.show(stage(), sel, scheduleService)
                .ifPresent(
                        save -> {
                            try {
                                SlotFormDialog.apply(scheduleService, sel, save);
                                refreshWeekStrip();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update slot", ex);
                            }
                        });
    }

    @FXML
    private void onSlotDelete() {
        deleteSlot(selectedWeeklySlot);
    }

    private void deleteSlot(RecurringSlot sel) {
        if (sel == null) {
            return;
        }
        if (!FormDialogSupport.confirmDelete(
                stage(),
                "Delete weekly slot \"" + sel.getTitle() + "\"?",
                "This removes the slot from the weekly template.")) {
            return;
        }
        try {
            scheduleService.deleteSlot(sel.getId());
            selectedWeeklySlot = null;
            updateWeeklySelectionLabel();
            refreshWeekStrip();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete slot", ex);
        }
    }

    @FXML
    private void onEventMonthPrev() {
        eventViewMonth = eventViewMonth.minusMonths(1);
        refreshMonthView();
    }

    @FXML
    private void onEventMonthNext() {
        eventViewMonth = eventViewMonth.plusMonths(1);
        refreshMonthView();
    }

    @FXML
    private void onEventAdd() {
        EventFormDialog.show(stage(), null)
                .ifPresent(
                        ev -> {
                            try {
                                scheduleService.createEvent(ev);
                                refresh();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create event", ex);
                            }
                        });
    }

    @FXML
    private void onEventEdit() {
        editEvent(eventTable.getSelectionModel().getSelectedItem());
    }

    private void editEvent(CalendarEvent sel) {
        if (sel == null) {
            return;
        }
        EventFormDialog.show(stage(), sel, ScheduleConflicts.joinDescription(scheduleService.findConflictsFor(sel)))
                .ifPresent(
                        ev -> {
                            try {
                                scheduleService.updateEvent(ev);
                                refresh();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update event", ex);
                            }
                        });
    }

    @FXML
    private void onEventDelete() {
        deleteEvent(eventTable.getSelectionModel().getSelectedItem());
    }

    private void deleteEvent(CalendarEvent sel) {
        if (sel == null) {
            return;
        }
        if (!FormDialogSupport.confirmDelete(
                stage(),
                "Delete event \"" + sel.getTitle() + "\"?",
                "Event-anchored tasks will lose this anchor (deadline cleared until you re-anchor).")) {
            return;
        }
        try {
            scheduleService.deleteEvent(sel.getId());
            refresh();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete event", ex);
        }
    }

    @FXML
    private void onEventRefresh() {
        refresh();
    }

    private void refreshMonthView() {
        eventMonthLabel.setText(eventViewMonth.format(MONTH_HEADING.withLocale(Locale.getDefault())));
        rebuildEventMonthGrid();
        refreshEventsList();
    }

    private void updateEventListHeading() {
        if (eventListHeading == null) {
            return;
        }
        LocalDate end = LocalDate.now().plusDays(ScheduleService.EVENTS_LIST_WINDOW_DAYS);
        eventListHeading.setText(
                "Events "
                        + LocalDate.now()
                        + " – "
                        + end
                        + " (next "
                        + ScheduleService.EVENTS_LIST_WINDOW_DAYS
                        + " days)");
    }

    private void rebuildEventMonthGrid() {
        eventMonthGrid.getChildren().clear();
        List<CalendarEvent> all = scheduleService.listAllEvents();
        Set<LocalDate> withEvents =
                all.stream().map(CalendarEvent::getEventDate).collect(Collectors.toCollection(HashSet::new));

        for (int c = 0; c < 7; c++) {
            DayOfWeek d = DayOfWeek.of(1 + c);
            Label hd = new Label(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()));
            eventMonthGrid.add(hd, c, 0);
        }

        LocalDate first = eventViewMonth.atDay(1);
        LocalDate cursor = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int i = 0; i < 42; i++) {
            LocalDate cellDate = cursor.plusDays(i);
            int row = 1 + i / 7;
            int col = i % 7;
            Button cell = new Button(Integer.toString(cellDate.getDayOfMonth()));
            cell.getStyleClass().add("calendar-day-cell");
            if (!cellDate.getMonth().equals(eventViewMonth.getMonth())) {
                cell.getStyleClass().add("calendar-day-other-month");
            }
            if (withEvents.contains(cellDate)) {
                cell.getStyleClass().add("calendar-day-has-events");
            }
            if (cellDate.equals(eventSelectedDate)) {
                cell.getStyleClass().add("calendar-day-selected");
            }
            LocalDate dCell = cellDate;
            cell.setOnAction(
                    ev -> {
                        eventSelectedDate = dCell;
                        if (!eventViewMonth.equals(YearMonth.from(dCell))) {
                            eventViewMonth = YearMonth.from(dCell);
                            eventMonthLabel.setText(
                                    eventViewMonth.format(MONTH_HEADING.withLocale(Locale.getDefault())));
                        }
                        rebuildEventMonthGrid();
                        refreshEventsList();
                    });
            eventMonthGrid.add(cell, col, row);
        }
    }

    private void refreshEventsList() {
        updateEventListHeading();
        List<CalendarEvent> upcoming = scheduleService.listEventsInNextDays();
        eventTable.setItems(FXCollections.observableArrayList(upcoming));
        if (upcoming.isEmpty()) {
            eventTable.setPlaceholder(
                    UiSupport.emptyStateLabel(
                            "No events in the next "
                                    + ScheduleService.EVENTS_LIST_WINDOW_DAYS
                                    + " days. Click Add event."));
        }
    }

    private void updateWeeklySelectionLabel() {
        if (weeklySelectionLabel == null) {
            return;
        }
        if (selectedWeeklySlot == null) {
            weeklySelectionLabel.setText("Click a template block to select.");
        } else {
            weeklySelectionLabel.setText(
                    "Selected: "
                            + selectedWeeklySlot.getTitle()
                            + " ("
                            + DayOfWeek.of(selectedWeeklySlot.getDayOfWeek())
                                    .getDisplayName(TextStyle.SHORT, Locale.getDefault())
                            + " "
                            + TIME.format(selectedWeeklySlot.getStartTime())
                            + "–"
                            + TIME.format(selectedWeeklySlot.getEndTime())
                            + ")");
        }
    }

    private void selectWeeklySlot(RecurringSlot slot) {
        selectedWeeklySlot = slot;
        updateWeeklySelectionLabel();
        if (weeklyScroll.getContent() instanceof Pane p) {
            p.lookupAll(".week-slot-block")
                    .forEach(
                            n -> {
                                if (n instanceof Region r) {
                                    r.getStyleClass().remove("work-slot-selected");
                                }
                            });
            String sid = slot.getId();
            p.lookupAll(".week-slot-block")
                    .forEach(
                            n -> {
                                if (n instanceof Region r && sid.equals(r.getUserData())) {
                                    r.getStyleClass().add("work-slot-selected");
                                }
                            });
        }
    }

    private void selectEventInTable(CalendarEvent event) {
        eventTable.getSelectionModel().select(event);
        eventTable.scrollTo(event);
    }

    private Pane buildWeeklyGrid(
            List<RecurringSlot> slots,
            List<CalendarEvent> weekEvents,
            LocalDate weekStart,
            double availWidth,
            double availHeight) {
        Map<Integer, List<RecurringSlot>> byDay = new HashMap<>();
        Map<LocalDate, List<CalendarEvent>> eventsByDate = new HashMap<>();
        Map<String, List<String>> assignedTitlesBySlotDate = assignedTitlesBySlotDate(weekStart);
        for (int d = 1; d <= 7; d++) {
            byDay.put(d, new java.util.ArrayList<>());
        }
        for (RecurringSlot s : slots) {
            byDay.get(s.getDayOfWeek()).add(s);
        }
        for (List<RecurringSlot> list : byDay.values()) {
            list.sort((a, b) -> a.getStartTime().compareTo(b.getStartTime()));
        }
        for (CalendarEvent e : weekEvents) {
            eventsByDate.computeIfAbsent(e.getEventDate(), k -> new java.util.ArrayList<>()).add(e);
        }
        for (List<CalendarEvent> list : eventsByDate.values()) {
            list.sort((a, b) -> a.getStartTime().compareTo(b.getStartTime()));
        }

        int startMin = WEEK_GRID_START_HOUR * 60;
        int endMin = WEEK_GRID_END_HOUR * 60;
        int spanMin = endMin - startMin;
        double gap = 4;
        double colHeaderGap = 4;
        // Fit inside the pane: day header + gap + column body == availHeight.
        double columnHeight =
                Math.max(120, availHeight - WEEK_HEADER_HEIGHT - colHeaderGap);
        double pxPerMinute = columnHeight / (double) spanMin;
        if (pxPerMinute < 0.2) {
            pxPerMinute = 0.2;
            columnHeight = spanMin * pxPerMinute;
        }
        double colW =
                Math.max(64, (availWidth - WEEK_RULER_WIDTH - gap * 8) / 7.0);
        if (availWidth < 100) {
            colW = DEFAULT_COLUMN_WIDTH;
            pxPerMinute = DEFAULT_PX_PER_MINUTE;
            columnHeight = spanMin * pxPerMinute;
        }
        double blockInnerW = Math.max(40, colW - 4);

        HBox root = new HBox(gap);
        root.setMinSize(availWidth, availHeight);
        root.setPrefSize(availWidth, availHeight);
        root.setMaxSize(availWidth, availHeight);
        VBox ruler = new VBox();
        ruler.setPrefWidth(WEEK_RULER_WIDTH);
        ruler.setMinWidth(WEEK_RULER_WIDTH);
        Region spacer = new Region();
        spacer.setPrefHeight(WEEK_HEADER_HEIGHT);
        ruler.getChildren().add(spacer);
        for (int h = WEEK_GRID_START_HOUR; h < WEEK_GRID_END_HOUR; h++) {
            Label lab = new Label(String.format("%02d:00", h));
            lab.setPrefHeight(60 * pxPerMinute);
            lab.setMinHeight(60 * pxPerMinute);
            ruler.getChildren().add(lab);
        }
        root.getChildren().add(ruler);

        for (int i = 0; i < 7; i++) {
            LocalDate dayDate = weekStart.plusDays(i);
            DayOfWeek dow = dayDate.getDayOfWeek();
            int dayVal = dow.getValue();

            StackPane column = new StackPane();
            column.setPrefWidth(colW);
            column.setMinWidth(colW);
            column.setMaxWidth(colW);
            column.setMinHeight(columnHeight);

            Region bg = new Region();
            bg.setPrefSize(colW, columnHeight);
            bg.setMinSize(colW, columnHeight);
            bg.setStyle("-fx-background-color: rgba(0,0,0,0.04);");
            column.getChildren().add(bg);

            Pane overlay = new Pane();
            overlay.setPrefSize(colW, columnHeight);
            overlay.setMinSize(colW, columnHeight);

            for (RecurringSlot s : byDay.get(dayVal)) {
                Label block =
                        timeBlockLabel(
                                s.getTitle() + "\n" + TIME.format(s.getStartTime()),
                                s.getStartTime().getHour() * 60 + s.getStartTime().getMinute(),
                                s.getEndTime().getHour() * 60 + s.getEndTime().getMinute(),
                                startMin,
                                endMin,
                                pxPerMinute,
                                blockInnerW);
                if (block == null) {
                    continue;
                }
                block.setUserData(s.getId());
                block.getStyleClass().add("week-slot-block");
                if (s.isWorkBlock()) {
                    block.getStyleClass().add("week-slot-work");
                }
                s.getGroupId()
                        .flatMap(scheduleService::findSlotGroup)
                        .ifPresent(
                                g -> {
                                    block.getStyleClass().add(g.getColor().styleClass());
                                    block.getStyleClass().add("week-slot-grouped");
                                });
                List<String> assigned =
                        assignedTitlesBySlotDate.getOrDefault(s.getId() + "|" + dayDate, List.of());
                UiTooltips.setOn(block, UiTooltips.forWorkBlock(s, dayDate, assigned));
                block.setContextMenu(slotContextMenu(s));
                block.setOnContextMenuRequested(ev -> selectWeeklySlot(s));
                block.setOnMouseClicked(
                        ev -> {
                            if (ev.getButton() != MouseButton.PRIMARY) {
                                return;
                            }
                            selectWeeklySlot(s);
                            if (ev.getClickCount() == 2) {
                                editSlot(s);
                            }
                        });
                overlay.getChildren().add(block);
            }

            List<CalendarEvent> dayEvents = eventsByDate.getOrDefault(dayDate, List.of());
            for (CalendarEvent e : dayEvents) {
                Label block =
                        timeBlockLabel(
                                e.getTitle() + "\n" + TIME.format(e.getStartTime()),
                                e.getStartTime().getHour() * 60 + e.getStartTime().getMinute(),
                                e.getEndTime().getHour() * 60 + e.getEndTime().getMinute(),
                                startMin,
                                endMin,
                                pxPerMinute,
                                blockInnerW);
                if (block == null) {
                    continue;
                }
                block.setUserData(e.getId());
                block.getStyleClass().add("week-event-block");
                UiTooltips.setOn(block, UiTooltips.forEvent(e));
                block.setContextMenu(eventContextMenu(e));
                block.setOnMouseClicked(
                        ev -> {
                            if (ev.getButton() != MouseButton.PRIMARY) {
                                return;
                            }
                            selectEventInTable(e);
                            if (ev.getClickCount() == 2) {
                                editEvent(e);
                            }
                        });
                overlay.getChildren().add(block);
            }

            column.getChildren().add(overlay);

            VBox header = new VBox();
            Label hlab =
                    new Label(
                            dow.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                    + " "
                                    + dayDate.getDayOfMonth());
            hlab.setStyle("-fx-font-weight: bold;");
            hlab.setPrefHeight(WEEK_HEADER_HEIGHT);
            hlab.setMinHeight(WEEK_HEADER_HEIGHT);
            header.getChildren().add(hlab);
            VBox colBox = new VBox(colHeaderGap, header, column);
            root.getChildren().add(colBox);
        }

        return root;
    }

    private Map<String, List<String>> assignedTitlesBySlotDate(LocalDate weekStart) {
        LocalDate weekEnd = weekStart.plusDays(6);
        Map<String, List<String>> map = new HashMap<>();
        for (Task t : taskService.listAllTasks()) {
            if (t.getAssignedSlotId().isEmpty() || t.getAssignedDate().isEmpty()) {
                continue;
            }
            LocalDate d = t.getAssignedDate().get();
            if (d.isBefore(weekStart) || d.isAfter(weekEnd)) {
                continue;
            }
            String key = t.getAssignedSlotId().get() + "|" + d;
            map.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(t.getTitle());
        }
        return map;
    }

    private static Label timeBlockLabel(
            String text,
            int sm,
            int em,
            int startMin,
            int endMin,
            double pxPerMinute,
            double blockWidth) {
        sm = Math.max(sm, startMin);
        em = Math.min(em, endMin);
        if (em <= sm) {
            return null;
        }
        double y = (sm - startMin) * pxPerMinute;
        double h = Math.max(6, (em - sm) * pxPerMinute);
        Label block = new Label(text);
        block.setLayoutX(2);
        block.setLayoutY(y);
        block.setPrefSize(blockWidth, h);
        block.setMinSize(blockWidth, h);
        block.setMaxSize(blockWidth, h);
        block.setWrapText(true);
        return block;
    }

    private ContextMenu slotContextMenu(RecurringSlot slot) {
        return new ContextMenu(
                UiMenus.item("Edit slot…", () -> editSlot(slot)),
                new SeparatorMenuItem(),
                UiMenus.item("Delete slot", () -> deleteSlot(slot)));
    }

    private ContextMenu eventContextMenu(CalendarEvent event) {
        return new ContextMenu(
                UiMenus.item("Edit event…", () -> editEvent(event)),
                new SeparatorMenuItem(),
                UiMenus.item("Delete event", () -> deleteEvent(event)));
    }

    private Stage stage() {
        return UiSupport.stage(eventTable);
    }
}
