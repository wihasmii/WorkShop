package com.workshop.service;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeeklyScheduleRruleTest {

    @Test
    void formatAndParseRoundTrip() {
        Set<DayOfWeek> days = EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY);
        String rrule = WeeklyScheduleRrule.format(days);
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE,FR", rrule);
        assertEquals(days, WeeklyScheduleRrule.parseWeekdays(rrule));
    }

    @Test
    void parseLegacyWeeklyRrule() {
        Set<DayOfWeek> days = WeeklyScheduleRrule.parseWeekdays("FREQ=WEEKLY;BYDAY=TU,TH");
        assertTrue(days.contains(DayOfWeek.TUESDAY));
        assertTrue(days.contains(DayOfWeek.THURSDAY));
        assertEquals(2, days.size());
    }
}
