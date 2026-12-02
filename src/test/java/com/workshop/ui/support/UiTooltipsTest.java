package com.workshop.ui.support;

import com.workshop.model.CalendarEvent;
import com.workshop.model.RecurringSlot;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiTooltipsTest {

    @Test
    void forTaskIncludesNotesAndOmitsEmptyNotesLine() {
        Task withNotes =
                new Task(
                        "1",
                        "Buy milk",
                        TaskStatus.OPEN,
                        Horizon.BACKLOG,
                        Priority.HIGH,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "From store",
                        LocalDateTime.now());
        String text = UiTooltips.forTask(withNotes, Map.of());
        assertTrue(text.contains("Buy milk"));
        assertTrue(text.contains("Horizon: BACKLOG"));
        assertTrue(text.contains("Priority: HIGH"));
        assertTrue(text.contains("Notes: From store"));
        assertFalse(text.contains("Deadline:"));

        Task noNotes =
                new Task(
                        "2",
                        "Plain",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.LOW,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDateTime.now());
        String plain = UiTooltips.forTask(noNotes, Map.of());
        assertFalse(plain.contains("Notes:"));
    }

    @Test
    void forTaskIncludesEffectiveDeadlineWhenAnchored() {
        CalendarEvent event =
                new CalendarEvent(
                        "e1",
                        "Trip",
                        LocalDate.of(2026, 7, 10),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null);
        Task anchored =
                new Task(
                        "3",
                        "Pack",
                        TaskStatus.OPEN,
                        Horizon.EVENT_ANCHORED,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        "e1",
                        -2,
                        null,
                        null,
                        null,
                        LocalDateTime.now());
        String text = UiTooltips.forTask(anchored, Map.of("e1", event));
        assertTrue(text.contains("Deadline: 2026-07-08"));
    }

    @Test
    void forEventOmitsBlankNotes() {
        CalendarEvent with =
                new CalendarEvent(
                        "e",
                        "Meet",
                        LocalDate.of(2026, 5, 1),
                        LocalTime.of(12, 0),
                        LocalTime.of(13, 0),
                        "Bring slides");
        assertTrue(UiTooltips.forEvent(with).contains("Notes: Bring slides"));

        CalendarEvent without =
                new CalendarEvent(
                        "e2",
                        "Meet",
                        LocalDate.of(2026, 5, 1),
                        LocalTime.of(12, 0),
                        LocalTime.of(13, 0),
                        "  ");
        assertFalse(UiTooltips.forEvent(without).contains("Notes:"));
    }

    @Test
    void forWorkBlockListsAssignedTitles() {
        RecurringSlot slot =
                new RecurringSlot(
                        "s1",
                        "Deep work",
                        1,
                        LocalTime.of(9, 0),
                        LocalTime.of(11, 0),
                        true);
        String text =
                UiTooltips.forWorkBlock(slot, LocalDate.of(2026, 5, 5), List.of("Task A", "Task B"));
        assertTrue(text.contains("Deep work"));
        assertTrue(text.contains("Assigned: Task A, Task B"));
        assertFalse(UiTooltips.forWorkBlock(slot, LocalDate.of(2026, 5, 5), List.of()).contains("Assigned:"));
    }

    @Test
    void truncateLongNotes() {
        String longNotes = "x".repeat(250);
        assertTrue(UiTooltips.truncate(longNotes).endsWith("…"));
        assertTrue(UiTooltips.truncate(longNotes).length() <= 200);
    }
}
