package com.workshop.db;

import com.workshop.model.CalendarEvent;
import com.workshop.model.RecurringSlot;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import com.workshop.MemoryDbExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class DaoTest {

    @Test
    void slotCrud() throws Exception {
        SlotDAO dao = new SlotDAO();
        String id = UUID.randomUUID().toString();
        RecurringSlot slot =
                new RecurringSlot(id, "Deep work", 2, LocalTime.of(9, 0), LocalTime.of(11, 0), true);
        dao.insert(slot);

        assertTrue(dao.findById(id).isPresent());
        assertEquals(1, dao.findByDayOfWeek(2).size());

        slot.setTitle("Focus");
        dao.update(slot);
        assertEquals("Focus", dao.findById(id).orElseThrow().getTitle());

        dao.delete(id);
        assertTrue(dao.findById(id).isEmpty());
    }

    @Test
    void eventCrud_and_findByDate() throws Exception {
        EventDAO dao = new EventDAO();
        String id = UUID.randomUUID().toString();
        LocalDate d = LocalDate.of(2026, 4, 17);
        CalendarEvent ev = new CalendarEvent(id, "Meetup", d, LocalTime.of(14, 0), LocalTime.of(15, 0), null);
        dao.insert(ev);

        assertEquals(1, dao.findByDate(d).size());
        Map<String, CalendarEvent> map = dao.findAllAsMap();
        assertEquals(1, map.size());
        assertEquals("Meetup", map.get(id).getTitle());

        dao.updateDate(id, d.plusDays(1));
        assertEquals(d.plusDays(1), dao.findById(id).orElseThrow().getEventDate());

        dao.delete(id);
        assertTrue(dao.findById(id).isEmpty());
    }

    @Test
    void eventFindAllOrdered() throws Exception {
        EventDAO dao = new EventDAO();
        LocalDate d1 = LocalDate.of(2026, 3, 1);
        LocalDate d2 = LocalDate.of(2026, 2, 1);
        dao.insert(new CalendarEvent(java.util.UUID.randomUUID().toString(), "Later", d1, LocalTime.of(10, 0), LocalTime.of(11, 0), null));
        dao.insert(new CalendarEvent(java.util.UUID.randomUUID().toString(), "Earlier", d2, LocalTime.of(9, 0), LocalTime.of(10, 0), null));
        assertEquals(2, dao.findAllOrderedByDate().size());
        assertEquals("Earlier", dao.findAllOrderedByDate().get(0).getTitle());
    }

    @Test
    void taskRoundTrip_and_anchorDeadline() throws Exception {
        TaskDAO tasks = new TaskDAO();
        String tid = UUID.randomUUID().toString();
        LocalDateTime created = LocalDateTime.of(2026, 4, 17, 8, 0);
        Task t =
                new Task(
                        tid,
                        "Ship MVP",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.HIGH,
                        0,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        null,
                        null,
                        created);
        tasks.insert(t);

        Task loaded = tasks.findById(tid).orElseThrow();
        assertEquals(Horizon.DAILY, loaded.getHorizon());
        assertEquals("FREQ=DAILY", loaded.getRrule().orElseThrow());
    }

    @Test
    void deletingEvent_nullsAnchorOnTask() throws Exception {
        EventDAO events = new EventDAO();
        TaskDAO tasks = new TaskDAO();

        String eid = UUID.randomUUID().toString();
        LocalDate day = LocalDate.of(2026, 5, 1);
        events.insert(new CalendarEvent(eid, "Trip", day, LocalTime.of(10, 0), LocalTime.of(11, 0), null));

        String tid = UUID.randomUUID().toString();
        Task t =
                new Task(
                        tid,
                        "Pack",
                        TaskStatus.OPEN,
                        Horizon.EVENT_ANCHORED,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        eid,
                        -2,
                        null,
                        null,
                        LocalDateTime.of(2026, 4, 1, 12, 0));
        tasks.insert(t);

        Map<String, CalendarEvent> mapBefore = events.findAllAsMap();
        assertTrue(tasks.findById(tid).orElseThrow().effectiveDeadline(mapBefore).isPresent());

        events.delete(eid);

        Task after = tasks.findById(tid).orElseThrow();
        assertTrue(after.getAnchorEventId().isEmpty());
    }

    @Test
    void taskAssignedDateAndPartialUpdates() throws Exception {
        TaskDAO tasks = new TaskDAO();
        String tid = UUID.randomUUID().toString();
        LocalDate day = LocalDate.of(2026, 6, 15);
        tasks.insert(
                new Task(
                        tid,
                        "Block task",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDateTime.of(2026, 6, 1, 8, 0)));
        tasks.updateWorkBlockAssignment(tid, "slot-1", day);
        assertEquals(1, tasks.findAssignedToDate(day).size());
        assertEquals(1, tasks.findAssignedToDate(day.minusDays(3)).size());
        assertTrue(tasks.findAssignedToDate(day.plusDays(1)).isEmpty());

        tasks.updateStatus(tid, TaskStatus.DONE);
        assertEquals(TaskStatus.DONE, tasks.findById(tid).orElseThrow().getStatus());

        tasks.setLastCompleted(tid, day);
        assertEquals(day, tasks.findById(tid).orElseThrow().getLastCompleted().orElseThrow());

        tasks.updatePriorityOrder(tid, 3);
        assertEquals(3, tasks.findById(tid).orElseThrow().getPriorityOrder().orElseThrow().intValue());
    }
}
