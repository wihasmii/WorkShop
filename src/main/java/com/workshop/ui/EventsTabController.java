package com.workshop.ui;

import com.workshop.model.CalendarEvent;
import com.workshop.service.ScheduleService;
import com.workshop.service.ServiceException;
import com.workshop.service.TaskService;
import com.workshop.ui.dialog.EventFormDialog;
import com.workshop.ui.dialog.FormDialogSupport;
import com.workshop.ui.support.UiSupport;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class EventsTabController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter MONTH_HEADING = DateTimeFormatter.ofPattern("MMMM yyyy");

    private final ScheduleService scheduleService;
    @SuppressWarnings("unused")
    private final TaskService taskService;

    private DailyViewRefresher dailyRefresher = () -> {};

    private YearMonth eventViewMonth = YearMonth.now();
    private LocalDate eventSelectedDate = LocalDate.now();

    @FXML private GridPane eventMonthGrid;
    @FXML private Label eventMonthLabel;
    @FXML private Label eventListHeading;
    @FXML private TableView<CalendarEvent> eventTable;
    @FXML private TableColumn<CalendarEvent, String> eventTitleColumn;
    @FXML private TableColumn<CalendarEvent, String> eventDateColumn;
    @FXML private TableColumn<CalendarEvent, String> eventStartColumn;
    @FXML private TableColumn<CalendarEvent, String> eventEndColumn;

    public EventsTabController(ScheduleService scheduleService, TaskService taskService) {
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
        refresh();
    }

    public void refresh() {
        refreshFullEventTab();
    }

    @FXML
    private void onEventMonthPrev() {
        eventViewMonth = eventViewMonth.minusMonths(1);
        rebuildEventMonthGrid();
        refreshEventsList();
    }

    @FXML
    private void onEventMonthNext() {
        eventViewMonth = eventViewMonth.plusMonths(1);
        rebuildEventMonthGrid();
        refreshEventsList();
    }

    @FXML
    private void onEventAdd() {
        EventFormDialog.show(stage(), null)
                .ifPresent(
                        ev -> {
                            try {
                                scheduleService.createEvent(ev);
                                refreshFullEventTab();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not create event", ex);
                            }
                        });
    }

    @FXML
    private void onEventEdit() {
        CalendarEvent sel = eventTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            return;
        }
        EventFormDialog.show(stage(), sel)
                .ifPresent(
                        ev -> {
                            try {
                                scheduleService.updateEvent(ev);
                                refreshFullEventTab();
                                dailyRefresher.refreshDailyView();
                            } catch (ServiceException ex) {
                                UiSupport.showError(stage(), "Could not update event", ex);
                            }
                        });
    }

    @FXML
    private void onEventDelete() {
        CalendarEvent sel = eventTable.getSelectionModel().getSelectedItem();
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
            refreshFullEventTab();
            dailyRefresher.refreshDailyView();
        } catch (ServiceException ex) {
            UiSupport.showError(stage(), "Could not delete event", ex);
        }
    }

    @FXML
    private void onEventRefresh() {
        refreshFullEventTab();
    }

    private void refreshFullEventTab() {
        eventMonthLabel.setText(eventViewMonth.format(MONTH_HEADING.withLocale(Locale.getDefault())));
        updateEventListHeading();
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
                            rebuildEventMonthGrid();
                        } else {
                            rebuildEventMonthGrid();
                        }
                        refreshEventsList();
                    });
            eventMonthGrid.add(cell, col, row);
        }
    }

    private void refreshEventsList() {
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

    private Stage stage() {
        return UiSupport.stage(eventTable);
    }
}
