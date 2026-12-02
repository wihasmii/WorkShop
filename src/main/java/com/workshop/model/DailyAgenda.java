package com.workshop.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Read model for the unified daily surface: recurring template slots, one-off events, work-block assignments,
 * and tasks that apply to this calendar day (recurrence + horizons + anchors).
 */
public record DailyAgenda(
        LocalDate date,
        List<RecurringSlot> recurringSlots,
        List<CalendarEvent> idiosyncraticEvents,
        List<Task> assignedTasks,
        List<Task> dueTasks) {}
