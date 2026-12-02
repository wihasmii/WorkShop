package com.workshop.service;

import com.workshop.model.CalendarEvent;
import com.workshop.model.RecurringSlot;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Detects time overlaps between one-off events and weekly template slots.
 * Intervals are half-open: touching at an endpoint is not a conflict.
 */
public final class ScheduleConflicts {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private ScheduleConflicts() {}

    public static boolean timesOverlap(LocalTime aStart, LocalTime aEnd, LocalTime bStart, LocalTime bEnd) {
        Objects.requireNonNull(aStart, "aStart");
        Objects.requireNonNull(aEnd, "aEnd");
        Objects.requireNonNull(bStart, "bStart");
        Objects.requireNonNull(bEnd, "bEnd");
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    /**
     * Human-readable conflict lines for {@code event} against same-day events and that day's weekly slots.
     */
    public static List<String> describe(
            CalendarEvent event, List<CalendarEvent> sameDayEvents, List<RecurringSlot> daySlots) {
        Objects.requireNonNull(event, "event");
        List<String> lines = new ArrayList<>();
        if (sameDayEvents != null) {
            for (CalendarEvent other : sameDayEvents) {
                if (other == null || event.getId().equals(other.getId())) {
                    continue;
                }
                if (timesOverlap(
                        event.getStartTime(),
                        event.getEndTime(),
                        other.getStartTime(),
                        other.getEndTime())) {
                    lines.add(
                            "Overlaps event \""
                                    + other.getTitle()
                                    + "\" ("
                                    + formatRange(other.getStartTime(), other.getEndTime())
                                    + ")");
                }
            }
        }
        if (daySlots != null) {
            for (RecurringSlot slot : daySlots) {
                if (slot == null) {
                    continue;
                }
                if (timesOverlap(
                        event.getStartTime(),
                        event.getEndTime(),
                        slot.getStartTime(),
                        slot.getEndTime())) {
                    lines.add(
                            "Overlaps weekly schedule \""
                                    + slot.getTitle()
                                    + "\" ("
                                    + formatRange(slot.getStartTime(), slot.getEndTime())
                                    + ")");
                }
            }
        }
        return List.copyOf(lines);
    }

    /** Map of event id → conflict description lines for every event in {@code events}. */
    public static Map<String, List<String>> describeAll(
            List<CalendarEvent> events, List<RecurringSlot> allSlots) {
        Map<String, List<CalendarEvent>> byDate = new HashMap<>();
        if (events != null) {
            for (CalendarEvent event : events) {
                byDate.computeIfAbsent(event.getEventDate().toString(), k -> new ArrayList<>()).add(event);
            }
        }
        Map<Integer, List<RecurringSlot>> slotsByDow = new HashMap<>();
        if (allSlots != null) {
            for (RecurringSlot slot : allSlots) {
                slotsByDow.computeIfAbsent(slot.getDayOfWeek(), k -> new ArrayList<>()).add(slot);
            }
        }
        Map<String, List<String>> out = new HashMap<>();
        if (events == null) {
            return Map.of();
        }
        for (CalendarEvent event : events) {
            int dow = event.getEventDate().getDayOfWeek().getValue();
            List<String> lines =
                    describe(
                            event,
                            byDate.getOrDefault(event.getEventDate().toString(), List.of()),
                            slotsByDow.getOrDefault(dow, List.of()));
            if (!lines.isEmpty()) {
                out.put(event.getId(), lines);
            }
        }
        return Map.copyOf(out);
    }

    public static String joinDescription(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        return String.join("\n", lines);
    }

    private static String formatRange(LocalTime start, LocalTime end) {
        return TIME.format(start) + "–" + TIME.format(end);
    }
}
