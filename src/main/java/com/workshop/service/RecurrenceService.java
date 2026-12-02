package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Task;
import com.workshop.model.enums.TaskStatus;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Expands horizon rules into the tasks that apply on a given calendar date (instances are not stored).
 * Visibility is driven by {@link com.workshop.model.enums.Horizon}; weekly-schedule weekdays are read from
 * internal {@code rrule} via {@link WeeklyScheduleRrule}.
 */
public final class RecurrenceService {

    private final TaskDAO taskDAO;
    private final EventDAO eventDAO;

    public RecurrenceService(TaskDAO taskDAO, EventDAO eventDAO) {
        this.taskDAO = taskDAO;
        this.eventDAO = eventDAO;
    }

    public Optional<CalendarEvent> findEvent(String eventId) {
        try {
            return eventDAO.findById(eventId);
        } catch (SQLException e) {
            throw new ServiceException("Failed to look up anchor event", e);
        }
    }

    /**
     * Tasks that should appear for planning on {@code date} (open items only; completion windows applied).
     */
    public List<Task> getTasksForDate(LocalDate date) {
        try {
            Map<String, CalendarEvent> eventMap = eventDAO.findAllAsMap();
            List<Task> all = taskDAO.findAll();
            List<Task> out = new ArrayList<>();
            for (Task t : all) {
                if (t.getStatus() != TaskStatus.OPEN) {
                    continue;
                }
                if (includeOnDate(t, date, eventMap)) {
                    out.add(t);
                }
            }
            return out;
        } catch (SQLException e) {
            throw new ServiceException("Failed to resolve tasks for date", e);
        }
    }

    boolean includeOnDate(Task t, LocalDate date, Map<String, CalendarEvent> eventMap) {
        return switch (t.getHorizon()) {
            case EVENT_ANCHORED -> includeEventAnchored(t, date, eventMap);
            case DAILY -> !completedOnCalendarDay(t, date);
            case WEEKLY_SCHEDULE -> includeWeeklySchedule(t, date);
            case WEEKLY_BACKLOG -> !completedInSameWeekAs(t, date);
            case BACKLOG -> true;
        };
    }

    private static boolean includeEventAnchored(Task t, LocalDate date, Map<String, CalendarEvent> eventMap) {
        return t.effectiveDeadline(eventMap).map(d -> d.equals(date)).orElse(false);
    }

    private static boolean completedOnCalendarDay(Task t, LocalDate date) {
        return t.getLastCompleted().map(d -> d.equals(date)).orElse(false);
    }

    private static boolean includeWeeklySchedule(Task t, LocalDate date) {
        Set<DayOfWeek> days = WeeklyScheduleRrule.parseWeekdays(t.getRrule().orElse(null));
        if (days.isEmpty() || !days.contains(date.getDayOfWeek())) {
            return false;
        }
        return !completedInSameWeekAs(t, date);
    }

    private static boolean completedInSameWeekAs(Task t, LocalDate date) {
        return t.getLastCompleted().map(lc -> sameWeek(lc, date)).orElse(false);
    }

    private static boolean sameWeek(LocalDate a, LocalDate b) {
        WeekFields wf = WeekFields.ISO;
        int y1 = a.get(wf.weekBasedYear());
        int y2 = b.get(wf.weekBasedYear());
        int w1 = a.get(wf.weekOfWeekBasedYear());
        int w2 = b.get(wf.weekOfWeekBasedYear());
        return y1 == y2 && w1 == w2;
    }
}
