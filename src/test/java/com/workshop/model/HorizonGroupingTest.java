package com.workshop.model;

import com.workshop.model.enums.Horizon;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Daily-tab list partitions for horizon model v2 (slice 1e). */
class HorizonGroupingTest {

    @Test
    void everyHorizonAppearsInExactlyOneDueList() {
        for (Horizon h : Horizon.values()) {
            boolean daily = h.inDailyBacklogList();
            boolean weekly = h.inWeeklyAnchoredList();
            assertTrue(daily ^ weekly, h + " should be in exactly one due list");
        }
    }

    @Test
    void dailyBacklogColumnMembers() {
        Set<Horizon> expected = EnumSet.of(Horizon.DAILY, Horizon.BACKLOG);
        for (Horizon h : Horizon.values()) {
            assertEquals(expected.contains(h), h.inDailyBacklogList(), h.name());
        }
    }

    @Test
    void weeklyAnchoredColumnMembers() {
        Set<Horizon> expected =
                EnumSet.of(Horizon.WEEKLY_BACKLOG, Horizon.WEEKLY_SCHEDULE, Horizon.EVENT_ANCHORED);
        for (Horizon h : Horizon.values()) {
            assertEquals(expected.contains(h), h.inWeeklyAnchoredList(), h.name());
        }
    }

    @Test
    void recurringTemplatesMatchCatalogRules() {
        assertTrue(Horizon.DAILY.isRecurringTemplate());
        assertTrue(Horizon.WEEKLY_BACKLOG.isRecurringTemplate());
        assertTrue(Horizon.WEEKLY_SCHEDULE.isRecurringTemplate());
        assertFalse(Horizon.BACKLOG.isRecurringTemplate());
        assertFalse(Horizon.EVENT_ANCHORED.isRecurringTemplate());
        assertTrue(Horizon.BACKLOG.isOneShot());
        assertTrue(Horizon.EVENT_ANCHORED.isOneShot());
    }
}
