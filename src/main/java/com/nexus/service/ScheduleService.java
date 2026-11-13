package com.nexus.service;

import com.nexus.db.EventDAO;
import com.nexus.db.SlotDAO;
import com.nexus.db.TaskDAO;
import com.nexus.model.CalendarEvent;
import com.nexus.model.DailyAgenda;
import com.nexus.model.RecurringSlot;
import com.nexus.model.Task;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
    private final EventDAO eventDAO;
    private final TaskDAO taskDAO;
    private final TaskService taskService;

    public ScheduleService(SlotDAO slotDAO, EventDAO eventDAO, TaskDAO taskDAO, TaskService taskService) {
        this.slotDAO = slotDAO;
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
        try {
            String id = UUID.randomUUID().toString();
            RecurringSlot slot = new RecurringSlot(id, title, day.getValue(), start, end, workBlock);
            slotDAO.insert(slot);
        } catch (SQLException e) {
            throw new ServiceException("Failed to create slot", e);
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
