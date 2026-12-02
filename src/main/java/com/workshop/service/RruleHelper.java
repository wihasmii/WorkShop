package com.workshop.service;

import java.time.DayOfWeek;
import java.util.Set;

/**
 * Legacy name kept for existing tests. Delegates to {@link WeeklyScheduleRrule}.
 *
 * @deprecated use {@link WeeklyScheduleRrule}
 */
@Deprecated
final class RruleHelper {

    private RruleHelper() {}

    static boolean isDailyRrule(String rrule) {
        return rrule != null && rrule.toUpperCase(java.util.Locale.ROOT).contains("FREQ=DAILY");
    }

    static boolean isWeeklyRrule(String rrule) {
        return rrule != null && rrule.toUpperCase(java.util.Locale.ROOT).contains("FREQ=WEEKLY");
    }

    static Set<DayOfWeek> parseByDays(String rrule) {
        return WeeklyScheduleRrule.parseWeekdays(rrule);
    }
}
