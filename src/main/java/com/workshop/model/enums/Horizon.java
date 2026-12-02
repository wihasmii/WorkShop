package com.workshop.model.enums;

/**
 * Task planning horizons (v2). Legacy DB value {@code WEEKLY} is rewritten by schema migration to
 * {@link #WEEKLY_BACKLOG} or {@link #WEEKLY_SCHEDULE}.
 */
public enum Horizon {
    /** No calendar due date — daily backlog column until done. */
    BACKLOG,
    /** Due every calendar day until completed for that day. */
    DAILY,
    /** Due within the ISO week; not tied to specific weekdays. */
    WEEKLY_BACKLOG,
    /** Recurs on selected weekdays (BYDAY stored in {@code rrule} until internalized). */
    WEEKLY_SCHEDULE,
    /**
     * A calendar deadline. Optional anchor event: while set, the date is the event plus offset;
     * otherwise the stored deadline is used.
     */
    EVENT_ANCHORED;

    /**
     * Recurring templates stay in the Tasks catalog after completion ({@code last_completed} only).
     * One-shots leave the catalog when {@code DONE}.
     */
    public boolean isRecurringTemplate() {
        return this == DAILY || this == WEEKLY_BACKLOG || this == WEEKLY_SCHEDULE;
    }

    /** Completes to {@code DONE} and is hidden from the main catalog. */
    public boolean isOneShot() {
        return !isRecurringTemplate();
    }

    /** Daily tab left due list: Daily + Backlog. */
    public boolean inDailyBacklogList() {
        return this == DAILY || this == BACKLOG;
    }

    /** Daily tab right due list: both weekly horizons + event-anchored. */
    public boolean inWeeklyAnchoredList() {
        return this == WEEKLY_BACKLOG || this == WEEKLY_SCHEDULE || this == EVENT_ANCHORED;
    }

    /**
     * Maps a DB {@code horizon} string. Legacy {@code WEEKLY} is not accepted — migrate first
     * ({@code DatabaseManager.initializeSchema}).
     */
    public static Horizon fromDb(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("horizon is required");
        }
        if ("WEEKLY".equals(value)) {
            throw new IllegalArgumentException(
                    "Legacy horizon WEEKLY found; schema migration to WEEKLY_BACKLOG / "
                            + "WEEKLY_SCHEDULE did not run. Restore a DB backup and restart WorkShop.");
        }
        return Horizon.valueOf(value);
    }

    public String toDb() {
        return name();
    }
}
