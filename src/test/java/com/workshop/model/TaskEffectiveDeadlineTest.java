package com.workshop.model;

import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskEffectiveDeadlineTest {

    @Test
    void effectiveDeadlineIsAnchorEventDatePlusOffset() {
        String eid = UUID.randomUUID().toString();
        LocalDate eventDay = LocalDate.of(2026, 7, 10);
        CalendarEvent event =
                new CalendarEvent(eid, "Dentist", eventDay, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        Task task = anchoredTask(eid, -2);

        assertEquals(eventDay.minusDays(2), task.effectiveDeadline(Map.of(eid, event)).orElseThrow());
    }

    @Test
    void effectiveDeadlineUsesZeroOffsetWhenNull() {
        String eid = UUID.randomUUID().toString();
        LocalDate eventDay = LocalDate.of(2026, 8, 1);
        CalendarEvent event =
                new CalendarEvent(eid, "Review", eventDay, LocalTime.of(14, 0), LocalTime.of(15, 0), null);
        Task task = anchoredTask(eid, null);

        assertEquals(eventDay, task.effectiveDeadline(Map.of(eid, event)).orElseThrow());
    }

    @Test
    void effectiveDeadlineFollowsEventDateInMap() {
        String eid = UUID.randomUUID().toString();
        LocalDate original = LocalDate.of(2026, 9, 1);
        LocalDate moved = LocalDate.of(2026, 9, 8);
        CalendarEvent before =
                new CalendarEvent(eid, "Trip", original, LocalTime.of(12, 0), LocalTime.of(13, 0), null);
        CalendarEvent after =
                new CalendarEvent(eid, "Trip", moved, LocalTime.of(12, 0), LocalTime.of(13, 0), null);
        Task task = anchoredTask(eid, -1);

        assertEquals(original.minusDays(1), task.effectiveDeadline(Map.of(eid, before)).orElseThrow());
        assertEquals(moved.minusDays(1), task.effectiveDeadline(Map.of(eid, after)).orElseThrow());
    }

    @Test
    void fixedDeadlineIsUsedWhenThereIsNoAnchor() {
        Task task = anchoredTask(null, null);
        task.setDeadline(LocalDate.of(2026, 11, 2));
        assertEquals(LocalDate.of(2026, 11, 2), task.effectiveDeadline(Map.of()).orElseThrow());
    }

    @Test
    void anchorWinsOverStoredDeadline() {
        String eid = UUID.randomUUID().toString();
        LocalDate eventDay = LocalDate.of(2026, 7, 10);
        CalendarEvent event =
                new CalendarEvent(eid, "Dentist", eventDay, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        Task task = anchoredTask(eid, 1);
        task.setDeadline(LocalDate.of(2026, 1, 1));
        assertEquals(eventDay.plusDays(1), task.effectiveDeadline(Map.of(eid, event)).orElseThrow());
    }

    @Test
    void effectiveDeadlineEmptyWhenAnchorMissingFromMap() {
        String eid = UUID.randomUUID().toString();
        Task task = anchoredTask(eid, 0);
        assertTrue(task.effectiveDeadline(Map.of()).isEmpty());
    }

    private static Task anchoredTask(String anchorEventId, Integer offsetDays) {
        return new Task(
                UUID.randomUUID().toString(),
                "Prep",
                TaskStatus.OPEN,
                Horizon.EVENT_ANCHORED,
                Priority.MEDIUM,
                null,
                null,
                null,
                anchorEventId,
                offsetDays,
                null,
                null,
                LocalDateTime.of(2026, 1, 1, 8, 0));
    }
}
