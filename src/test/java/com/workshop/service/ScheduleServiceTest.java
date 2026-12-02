package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.SlotDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.DailyAgenda;
import com.workshop.model.RecurringSlot;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.workshop.MemoryDbExtension;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class ScheduleServiceTest {

    @Test
    void buildDailyAgendaAggregatesSlotsEventsAndTasks() throws SQLException {
        SlotDAO slotDAO = new SlotDAO();
        EventDAO eventDAO = new EventDAO();
        TaskDAO taskDAO = new TaskDAO();

        String sid = UUID.randomUUID().toString();
        slotDAO.insert(
                new RecurringSlot(
                        sid, "Focus", DayOfWeek.MONDAY.getValue(), LocalTime.of(9, 0), LocalTime.of(10, 0), true));

        LocalDate monday = LocalDate.of(2026, 6, 8);
        String eid = UUID.randomUUID().toString();
        eventDAO.insert(new CalendarEvent(eid, "Dentist", monday, LocalTime.of(11, 0), LocalTime.of(11, 30), null));

        String tid = UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        tid,
                        "Paperwork",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.LOW,
                        null,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDateTime.of(2026, 6, 1, 9, 0)));
        taskDAO.updateWorkBlockAssignment(tid, sid, monday);

        RecurrenceService recurrenceService = new RecurrenceService(taskDAO, eventDAO);
        TaskService taskService = new TaskService(taskDAO, recurrenceService);
        ScheduleService scheduleService = new ScheduleService(slotDAO, eventDAO, taskDAO, taskService);

        DailyAgenda agenda = scheduleService.buildDailyAgenda(monday);
        assertEquals(monday, agenda.date());
        assertEquals(1, agenda.recurringSlots().size());
        assertEquals(1, agenda.idiosyncraticEvents().size());
        assertEquals(1, agenda.assignedTasks().size());
        assertEquals(1, agenda.dueTasks().size());
    }

    @Test
    void updateEventDateNotifiesTaskService() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        TaskDAO taskDAO = new TaskDAO();
        String eid = UUID.randomUUID().toString();
        LocalDate d0 = LocalDate.of(2026, 8, 1);
        eventDAO.insert(new CalendarEvent(eid, "Meet", d0, LocalTime.of(10, 0), LocalTime.of(11, 0), null));
        String tid = UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        tid,
                        "Prep",
                        TaskStatus.OPEN,
                        Horizon.EVENT_ANCHORED,
                        Priority.HIGH,
                        null,
                        null,
                        null,
                        eid,
                        0,
                        null,
                        null,
                        LocalDateTime.of(2026, 7, 1, 8, 0)));

        RecurrenceService recurrenceService = new RecurrenceService(taskDAO, eventDAO);
        TaskService taskService = new TaskService(taskDAO, recurrenceService);
        taskService.setActiveDate(d0);
        ScheduleService scheduleService = new ScheduleService(new SlotDAO(), eventDAO, taskDAO, taskService);

        assertEquals(1, taskService.getDailyTasks().size());
        LocalDate d1 = d0.plusDays(3);
        scheduleService.updateEventDate(eid, d1);
        taskService.setActiveDate(d1);
        assertEquals(1, taskService.getTasksForDate(d1).size());
    }

    @Test
    void updateEventRefreshesAnchoredTaskOnNewEffectiveDeadline() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        TaskDAO taskDAO = new TaskDAO();
        String eid = UUID.randomUUID().toString();
        LocalDate eventDay = LocalDate.of(2026, 10, 20);
        eventDAO.insert(
                new CalendarEvent(
                        eid, "Interview", eventDay, LocalTime.of(15, 0), LocalTime.of(16, 0), null));

        String tid = UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        tid,
                        "Prepare portfolio",
                        TaskStatus.OPEN,
                        Horizon.EVENT_ANCHORED,
                        Priority.HIGH,
                        null,
                        null,
                        null,
                        eid,
                        -1,
                        null,
                        null,
                        LocalDateTime.of(2026, 9, 1, 8, 0)));

        RecurrenceService recurrenceService = new RecurrenceService(taskDAO, eventDAO);
        TaskService taskService = new TaskService(taskDAO, recurrenceService);
        ScheduleService scheduleService =
                new ScheduleService(new SlotDAO(), eventDAO, taskDAO, taskService);

        LocalDate oldDeadline = eventDay.minusDays(1);
        taskService.setActiveDate(oldDeadline);
        assertEquals(1, taskService.getDailyTasks().size());

        LocalDate newEventDay = eventDay.plusDays(5);
        LocalDate newDeadline = newEventDay.minusDays(1);
        scheduleService.updateEvent(
                new CalendarEvent(
                        eid,
                        "Interview",
                        newEventDay,
                        LocalTime.of(15, 0),
                        LocalTime.of(16, 0),
                        null));

        taskService.setActiveDate(oldDeadline);
        assertTrue(taskService.getDailyTasks().isEmpty());

        taskService.setActiveDate(newDeadline);
        assertEquals(1, taskService.getDailyTasks().size());
        assertEquals(tid, taskService.getDailyTasks().getFirst().getId());
    }
}
