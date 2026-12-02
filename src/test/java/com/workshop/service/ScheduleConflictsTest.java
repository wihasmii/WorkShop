package com.workshop.service;

import com.workshop.model.CalendarEvent;
import com.workshop.model.RecurringSlot;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleConflictsTest {

    @Test
    void timesOverlapDetectsInteriorOverlapButNotTouchingEndpoints() {
        assertTrue(
                ScheduleConflicts.timesOverlap(
                        LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(9, 30), LocalTime.of(10, 30)));
        assertFalse(
                ScheduleConflicts.timesOverlap(
                        LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(10, 0), LocalTime.of(11, 0)));
    }

    @Test
    void describeReportsEventAndWeeklySlotConflicts() {
        LocalDate day = LocalDate.of(2026, 6, 8); // Monday
        CalendarEvent a =
                new CalendarEvent("a", "Dentist", day, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        CalendarEvent b =
                new CalendarEvent("b", "Call", day, LocalTime.of(9, 30), LocalTime.of(10, 30), null);
        RecurringSlot slot =
                new RecurringSlot("s", "Focus", 1, LocalTime.of(9, 45), LocalTime.of(11, 0), true);

        List<String> lines = ScheduleConflicts.describe(a, List.of(a, b), List.of(slot));
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).contains("Call"));
        assertTrue(lines.get(1).contains("Focus"));
    }

    @Test
    void describeAllIndexesConflictsByEventId() {
        LocalDate day = LocalDate.of(2026, 6, 8);
        CalendarEvent a =
                new CalendarEvent("a", "A", day, LocalTime.of(9, 0), LocalTime.of(10, 0), null);
        CalendarEvent b =
                new CalendarEvent("b", "B", day, LocalTime.of(9, 30), LocalTime.of(10, 30), null);
        CalendarEvent clear =
                new CalendarEvent("c", "C", day, LocalTime.of(14, 0), LocalTime.of(15, 0), null);

        Map<String, List<String>> map =
                ScheduleConflicts.describeAll(List.of(a, b, clear), List.of());
        assertTrue(map.containsKey("a"));
        assertTrue(map.containsKey("b"));
        assertFalse(map.containsKey("c"));
    }
}
