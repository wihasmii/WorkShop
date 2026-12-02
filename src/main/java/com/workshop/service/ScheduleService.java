package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.SlotDAO;
import com.workshop.db.SlotGroupDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.DailyAgenda;
import com.workshop.model.RecurringSlot;
import com.workshop.model.SlotGroup;
import com.workshop.model.Task;
import com.workshop.model.enums.ProjectColor;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Recurring schedule template, one-off events, and the unified daily agenda aggregate.
 */
public final class ScheduleService {

    /** Events tab / catalog-style lists. */
    public static final int EVENTS_LIST_WINDOW_DAYS = 30;

    /** Home dashboard “Upcoming events” pane. */
    public static final int HOME_UPCOMING_EVENTS_DAYS = 14;

    private final SlotDAO slotDAO;
    private final SlotGroupDAO slotGroupDAO;
    private final EventDAO eventDAO;
    private final TaskDAO taskDAO;
    private final TaskService taskService;

    public ScheduleService(SlotDAO slotDAO, EventDAO eventDAO, TaskDAO taskDAO, TaskService taskService) {
        this(slotDAO, new SlotGroupDAO(), eventDAO, taskDAO, taskService);
    }

    public ScheduleService(
            SlotDAO slotDAO,
            SlotGroupDAO slotGroupDAO,
            EventDAO eventDAO,
            TaskDAO taskDAO,
            TaskService taskService) {
        this.slotDAO = slotDAO;
        this.slotGroupDAO = slotGroupDAO;
        this.eventDAO = eventDAO;
        this.taskDAO = taskDAO;
        this.taskService = taskService;
    }

    public List<RecurringSlot> getSlotsForDay(DayOfWeek day) {
        try {
            return slotDAO.findByDayOfWeek(day.getValue());
        } catch (SQLException e) {
            throw new ServiceException("Failed to load recurring slots", e);
        }
    }

    public List<RecurringSlot> listAllSlots() {
        try {
            return slotDAO.findAll();
        } catch (SQLException e) {
            throw new ServiceException("Failed to list slots", e);
        }
    }

    public void createSlot(String title, DayOfWeek day, LocalTime start, LocalTime end, boolean workBlock) {
        createSlots(title, List.of(day), start, end, workBlock, null);
    }

    /**
     * Creates one slot row per day. Edits stay per-row elsewhere.
     * @param groupId existing group, or null
     */
    public void createSlots(
            String title,
            List<DayOfWeek> days,
            LocalTime start,
            LocalTime end,
            boolean workBlock,
            String groupId) {
        if (days == null || days.isEmpty()) {
            throw new ServiceException("Select at least one day.");
        }
        try {
            for (DayOfWeek day : days) {
                slotDAO.insert(
                        new RecurringSlot(
                                UUID.randomUUID().toString(),
                                title,
                                day.getValue(),
                                start,
                                end,
                                workBlock,
                                groupId));
            }
        } catch (SQLException e) {
            throw new ServiceException("Failed to create slot", e);
        }
    }

    public List<SlotGroup> listSlotGroups() {
        try {
            return slotGroupDAO.findAll();
        } catch (SQLException e) {
            throw new ServiceException("Failed to list slot groups", e);
        }
    }

    public Optional<SlotGroup> findSlotGroup(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        try {
            return slotGroupDAO.findById(id);
        } catch (SQLException e) {
            throw new ServiceException("Failed to load slot group", e);
        }
    }

    public SlotGroup createSlotGroup(String name, ProjectColor color) {
        if (name == null || name.isBlank()) {
            throw new ServiceException("Group name is required.");
        }
        try {
            SlotGroup group =
                    new SlotGroup(
                            UUID.randomUUID().toString(),
                            name.strip(),
                            color != null ? color : ProjectColor.TEAL);
            slotGroupDAO.insert(group);
            return group;
        } catch (SQLException e) {
            throw new ServiceException("Failed to create slot group", e);
        }
    }

    public void updateSlot(RecurringSlot slot) {
        try {
            slotDAO.update(slot);
        } catch (SQLException e) {
            throw new ServiceException("Failed to update slot", e);
        }
    }

    public void deleteSlot(String slotId) {
        try {
            slotDAO.delete(slotId);
        } catch (SQLException e) {
            throw new ServiceException("Failed to delete slot", e);
        }
    }

    public void createEvent(CalendarEvent event) {
        try {
            eventDAO.insert(event);
        } catch (SQLException e) {
            throw new ServiceException("Failed to create event", e);
        }
    }

    public List<CalendarEvent> listAllEvents() {
        try {
            return eventDAO.findAllOrderedByDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to list events", e);
        }
    }

    /**
     * Events eligible as task anchors: today or future. When editing, {@code includeEventId} is kept even if
     * that event is in the past so the existing anchor remains selectable.
     */
    public List<CalendarEvent> listEventsForAnchorPicker(String includeEventId) {
        LocalDate today = LocalDate.now();
        List<CalendarEvent> out = new ArrayList<>();
        for (CalendarEvent e : listAllEvents()) {
            if (!e.getEventDate().isBefore(today)) {
                out.add(e);
            }
        }
        if (includeEventId != null && !includeEventId.isBlank()) {
            boolean already =
                    out.stream().anyMatch(e -> includeEventId.equals(e.getId()));
            if (!already) {
                listAllEvents().stream()
                        .filter(e -> includeEventId.equals(e.getId()))
                        .findFirst()
                        .ifPresent(out::add);
            }
        }
        out.sort(Comparator.comparing(CalendarEvent::getEventDate).thenComparing(CalendarEvent::getStartTime));
        return out;
    }

    /** Events from today through today + {@link #EVENTS_LIST_WINDOW_DAYS}, chronological. */
    public List<CalendarEvent> listEventsInNextDays() {
        return listEventsInNextDays(EVENTS_LIST_WINDOW_DAYS);
    }

    /** Home upcoming list: today through today + {@link #HOME_UPCOMING_EVENTS_DAYS}. */
    public List<CalendarEvent> listHomeUpcomingEvents() {
        return listEventsInNextDays(HOME_UPCOMING_EVENTS_DAYS);
    }

    /**
     * Conflict lines for Home upcoming events (event↔event and event↔weekly slot overlaps).
     * Keys are event ids; absent key means no conflict.
     */
    public Map<String, List<String>> findHomeUpcomingConflicts() {
        return ScheduleConflicts.describeAll(listHomeUpcomingEvents(), listAllSlots());
    }

    /** Conflict lines for a single event against same-day events and that day's weekly slots. */
    public List<String> findConflictsFor(CalendarEvent event) {
        if (event == null) {
            return List.of();
        }
        LocalDate date = event.getEventDate();
        List<CalendarEvent> sameDay = listEventsBetween(date, date);
        List<RecurringSlot> daySlots =
                listAllSlots().stream()
                        .filter(s -> s.getDayOfWeek() == date.getDayOfWeek().getValue())
                        .toList();
        return ScheduleConflicts.describe(event, sameDay, daySlots);
    }

    /** Events from today through today + {@code windowDays} (inclusive), chronological. */
    public List<CalendarEvent> listEventsInNextDays(int windowDays) {
        if (windowDays < 0) {
            throw new IllegalArgumentException("windowDays must be >= 0");
        }
        LocalDate start = LocalDate.now();
        LocalDate end = start.plusDays(windowDays);
        return listEventsBetween(start, end);
    }

    /** Inclusive date range, chronological. */
    public List<CalendarEvent> listEventsBetween(LocalDate start, LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) {
            throw new IllegalArgumentException("Invalid date range");
        }
        return listAllEvents().stream()
                .filter(e -> !e.getEventDate().isBefore(start) && !e.getEventDate().isAfter(end))
                .sorted(Comparator.comparing(CalendarEvent::getEventDate).thenComparing(CalendarEvent::getStartTime))
                .toList();
    }

    public void updateEvent(CalendarEvent event) {
        try {
            eventDAO.update(event);
            taskService.notifyAnchoredTasksChanged(event.getId());
        } catch (SQLException e) {
            throw new ServiceException("Failed to update event", e);
        }
    }

    public void deleteEvent(String eventId) {
        try {
            eventDAO.delete(eventId);
        } catch (SQLException e) {
            throw new ServiceException("Failed to delete event", e);
        }
    }

    public void updateEventDate(String eventId, LocalDate newDate) {
        try {
            eventDAO.updateDate(eventId, newDate);
            taskService.notifyAnchoredTasksChanged(eventId);
        } catch (SQLException e) {
            throw new ServiceException("Failed to update event date", e);
        }
    }

    public DailyAgenda buildDailyAgenda(LocalDate date) {
        try {
            int dow = date.getDayOfWeek().getValue();
            List<RecurringSlot> slots = slotDAO.findByDayOfWeek(dow);
            List<CalendarEvent> events = eventDAO.findByDate(date);
            List<Task> assigned = taskDAO.findAssignedToDate(date);
            List<Task> due = taskService.getTasksForDate(date);
            return new DailyAgenda(date, slots, events, assigned, due);
        } catch (SQLException e) {
            throw new ServiceException("Failed to build daily agenda", e);
        }
    }
}
