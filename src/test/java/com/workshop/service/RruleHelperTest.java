package com.workshop.service;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compatibility coverage for deprecated {@link RruleHelper}. */
class RruleHelperTest {

    @Test
    void parseByDaysDelegates() {
        Set<DayOfWeek> days = RruleHelper.parseByDays("FREQ=WEEKLY;BYDAY=MO,WE,FR");
        assertEquals(3, days.size());
        assertTrue(days.contains(DayOfWeek.MONDAY));
    }

    @Test
    void freqHelpers() {
        assertTrue(RruleHelper.isDailyRrule("FREQ=DAILY"));
        assertTrue(RruleHelper.isWeeklyRrule("FREQ=WEEKLY;BYDAY=TU"));
    }
}
