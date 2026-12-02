package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.workshop.MemoryDbExtension;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class RecurrenceServiceTest {

    private static Task newTask(
            String id,
            Horizon horizon,
            String rrule,
            LocalDate lastCompleted,
            String anchorEventId,
            Integer anchorDays) {
        return new Task(
                id,
                "t",
                TaskStatus.OPEN,
                horizon,
                Priority.MEDIUM,
                null,
                rrule,
                lastCompleted,
                anchorEventId,
                anchorDays,
                null,
                null,
                LocalDateTime.of(2026, 1, 1, 8, 0));
    }

    @Test
    void dailyHiddenAfterCompletedTodayWithoutRrule() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.DAILY, null, null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate day = LocalDate.of(2026, 6, 10);
        assertEquals(1, rs.getTasksForDate(day).size());

        taskDAO.setLastCompleted(id, day);
        assertTrue(rs.getTasksForDate(day).isEmpty());
    }

    @Test
    void weeklyShowsOnMatchingWeekday() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.WEEKLY_SCHEDULE, "FREQ=WEEKLY;BYDAY=MO", null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate tuesday = LocalDate.of(2026, 6, 9);
        assertEquals(1, rs.getTasksForDate(monday).size());
        assertTrue(rs.getTasksForDate(tuesday).isEmpty());
    }

    @Test
    void eventAnchoredMatchesEffectiveDeadline() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        TaskDAO taskDAO = new TaskDAO();
        String eid = UUID.randomUUID().toString();
        LocalDate eventDay = LocalDate.of(2026, 7, 1);
        eventDAO.insert(new CalendarEvent(eid, "Fly", eventDay, LocalTime.of(12, 0), LocalTime.of(13, 0), null));

        String tid = UUID.randomUUID().toString();
        taskDAO.insert(newTask(tid, Horizon.EVENT_ANCHORED, null, null, eid, -1));

        RecurrenceService rs = new RecurrenceService(taskDAO, eventDAO);
        LocalDate deadline = eventDay.minusDays(1);
        List<Task> onDeadline = rs.getTasksForDate(deadline);
        assertEquals(1, onDeadline.size());
        assertTrue(rs.getTasksForDate(eventDay).isEmpty());
    }

    @Test
    void dailyTaskReappearsOnNextDayAfterCompletion() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.DAILY, null, null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate tuesday = monday.plusDays(1);

        assertEquals(1, rs.getTasksForDate(monday).size());
        taskDAO.setLastCompleted(id, monday);
        assertTrue(rs.getTasksForDate(monday).isEmpty());
        assertEquals(1, rs.getTasksForDate(tuesday).size());
    }

    @Test
    void weeklyTaskHiddenForRestOfWeekAfterCompletion() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.WEEKLY_SCHEDULE, "FREQ=WEEKLY;BYDAY=MO", null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate wednesday = LocalDate.of(2026, 6, 10);
        LocalDate nextMonday = LocalDate.of(2026, 6, 15);

        assertEquals(1, rs.getTasksForDate(monday).size());
        taskDAO.setLastCompleted(id, monday);
        assertTrue(rs.getTasksForDate(wednesday).isEmpty());
        assertEquals(1, rs.getTasksForDate(nextMonday).size());
    }

    @Test
    void weeklyBacklogAppearsAnyDayUntilCompletedThatWeek() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.WEEKLY_BACKLOG, null, null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate wednesday = LocalDate.of(2026, 6, 10);
        LocalDate nextMonday = LocalDate.of(2026, 6, 15);

        assertEquals(1, rs.getTasksForDate(monday).size());
        assertEquals(1, rs.getTasksForDate(wednesday).size());
        taskDAO.setLastCompleted(id, wednesday);
        assertTrue(rs.getTasksForDate(monday).isEmpty());
        assertTrue(rs.getTasksForDate(wednesday).isEmpty());
        assertEquals(1, rs.getTasksForDate(nextMonday).size());
    }

    @Test
    void weeklyWeekBoundaryUsesIsoWeekNotCalendarWeek() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.WEEKLY_SCHEDULE, "FREQ=WEEKLY;BYDAY=SU", null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate sundayDec28 = LocalDate.of(2025, 12, 28);
        LocalDate sundayJan4 = LocalDate.of(2026, 1, 4);

        taskDAO.setLastCompleted(id, sundayDec28);
        assertTrue(rs.getTasksForDate(sundayDec28).isEmpty());
        assertEquals(1, rs.getTasksForDate(sundayJan4).size());
    }

    @Test
    void backlogOpenTaskAppearsEveryDay() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.BACKLOG, null, null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        LocalDate a = LocalDate.of(2026, 3, 1);
        LocalDate b = LocalDate.of(2026, 11, 20);
        assertEquals(1, rs.getTasksForDate(a).size());
        assertEquals(1, rs.getTasksForDate(b).size());
    }

    @Test
    void weeklyBacklogHiddenAcrossIsoWeekBoundaryAfterCompletion() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String id = UUID.randomUUID().toString();
        taskDAO.insert(newTask(id, Horizon.WEEKLY_BACKLOG, null, null, null, null));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        // ISO week 1 of 2026 starts Mon 2025-12-29; Sun 2026-01-04 is still that week;
        // Mon 2026-01-05 starts the next ISO week.
        LocalDate sundayInWeek = LocalDate.of(2026, 1, 4);
        LocalDate nextMonday = LocalDate.of(2026, 1, 5);

        taskDAO.setLastCompleted(id, sundayInWeek);
        assertTrue(rs.getTasksForDate(sundayInWeek).isEmpty());
        assertEquals(1, rs.getTasksForDate(nextMonday).size());
    }
}
