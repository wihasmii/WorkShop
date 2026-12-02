package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.SlotDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.workshop.MemoryDbExtension;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class ScheduleServiceAnchorEventsTest {

    @Test
    void anchorPickerExcludesPastEventsButKeepsExistingAnchor() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        LocalDate past = LocalDate.now().minusDays(10);
        LocalDate future = LocalDate.now().plusDays(5);
        String pastId = UUID.randomUUID().toString();
        String futureId = UUID.randomUUID().toString();
        eventDAO.insert(
                new CalendarEvent(pastId, "Old", past, LocalTime.NOON, LocalTime.NOON.plusHours(1), null));
        eventDAO.insert(
                new CalendarEvent(
                        futureId, "Soon", future, LocalTime.of(9, 0), LocalTime.of(10, 0), null));

        ScheduleService schedule =
                new ScheduleService(
                        new SlotDAO(),
                        eventDAO,
                        new TaskDAO(),
                        new TaskService(new TaskDAO(), new RecurrenceService(new TaskDAO(), eventDAO)));

        var picker = schedule.listEventsForAnchorPicker(null);
        assertEquals(1, picker.size());
        assertEquals(futureId, picker.getFirst().getId());

        var withPast = schedule.listEventsForAnchorPicker(pastId);
        assertEquals(2, withPast.size());
        assertTrue(withPast.stream().anyMatch(e -> e.getId().equals(pastId)));
        assertTrue(withPast.stream().anyMatch(e -> e.getId().equals(futureId)));
    }

    @Test
    void listEventsInNextDaysIncludesTodayThroughWindow() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        LocalDate today = LocalDate.now();
        eventDAO.insert(
                new CalendarEvent(
                        UUID.randomUUID().toString(),
                        "Today",
                        today,
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));
        eventDAO.insert(
                new CalendarEvent(
                        UUID.randomUUID().toString(),
                        "Far",
                        today.plusDays(ScheduleService.EVENTS_LIST_WINDOW_DAYS + 1),
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));

        ScheduleService schedule =
                new ScheduleService(
                        new SlotDAO(),
                        eventDAO,
                        new TaskDAO(),
                        new TaskService(new TaskDAO(), new RecurrenceService(new TaskDAO(), eventDAO)));

        var list = schedule.listEventsInNextDays();
        assertEquals(1, list.size());
        assertEquals("Today", list.getFirst().getTitle());
    }

    @Test
    void listEventsBetweenInclusiveRange() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        LocalDate start = LocalDate.of(2026, 6, 1);
        eventDAO.insert(
                new CalendarEvent(
                        UUID.randomUUID().toString(),
                        "In",
                        start.plusDays(2),
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));
        eventDAO.insert(
                new CalendarEvent(
                        UUID.randomUUID().toString(),
                        "Out",
                        start.plusDays(10),
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));

        ScheduleService schedule =
                new ScheduleService(
                        new SlotDAO(),
                        eventDAO,
                        new TaskDAO(),
                        new TaskService(new TaskDAO(), new RecurrenceService(new TaskDAO(), eventDAO)));

        var list = schedule.listEventsBetween(start, start.plusDays(6));
        assertEquals(1, list.size());
        assertEquals("In", list.getFirst().getTitle());
    }

    @Test
    void listHomeUpcomingEventsUsesFourteenDayWindow() throws SQLException {
        EventDAO eventDAO = new EventDAO();
        LocalDate today = LocalDate.now();
        eventDAO.insert(
                new CalendarEvent(
                        UUID.randomUUID().toString(),
                        "InWindow",
                        today.plusDays(ScheduleService.HOME_UPCOMING_EVENTS_DAYS),
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));
        eventDAO.insert(
                new CalendarEvent(
                        UUID.randomUUID().toString(),
                        "Outside",
                        today.plusDays(ScheduleService.HOME_UPCOMING_EVENTS_DAYS + 1),
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));

        ScheduleService schedule =
                new ScheduleService(
                        new SlotDAO(),
                        eventDAO,
                        new TaskDAO(),
                        new TaskService(new TaskDAO(), new RecurrenceService(new TaskDAO(), eventDAO)));

        var list = schedule.listHomeUpcomingEvents();
        assertEquals(1, list.size());
        assertEquals("InWindow", list.getFirst().getTitle());
    }
}
