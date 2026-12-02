package com.workshop.service;

import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;
import com.workshop.model.enums.ProjectStatus;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectTimelineTest {

    @Test
    void offsetDaysClampToTheFormRange() {
        LocalDate anchor = LocalDate.of(2026, 1, 1);
        assertEquals(10, ProjectTimeline.offsetDays(anchor, anchor.plusDays(10)));
        assertEquals(ProjectTimeline.MAX_OFFSET_DAYS, ProjectTimeline.offsetDays(anchor, anchor.plusDays(9000)));
        assertEquals(ProjectTimeline.MIN_OFFSET_DAYS, ProjectTimeline.offsetDays(anchor, anchor.minusDays(9000)));
    }

    @Test
    void backlogProjectHasNoTimeline() {
        Project backlog =
                new Project(
                        "p",
                        "Later",
                        null,
                        null,
                        null,
                        null,
                        ProjectStatus.OPEN,
                        null,
                        LocalDateTime.of(2026, 10, 1, 9, 0));
        assertTrue(
                ProjectTimeline.compose(backlog, List.of(), List.of(), Map.of(), LocalDate.of(2026, 10, 1))
                        .isEmpty());
    }

    @Test
    void singleDayRangePlacesTheDeadlineAtTheEnd() {
        CalendarEvent event =
                new CalendarEvent(
                        "evt",
                        "Review",
                        LocalDate.of(2026, 10, 8),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null);
        Project project =
                new Project(
                        "p",
                        "Launch",
                        null,
                        null,
                        "evt",
                        0,
                        ProjectStatus.OPEN,
                        null,
                        LocalDateTime.of(2026, 10, 1, 9, 0));
        ProjectTimeline timeline =
                ProjectTimeline.compose(
                                project,
                                List.of(),
                                List.of(),
                                Map.of("evt", event),
                                LocalDate.of(2026, 10, 8))
                        .orElseThrow();
        assertEquals(LocalDate.of(2026, 10, 8), timeline.rangeStart());
        assertEquals(LocalDate.of(2026, 10, 8), timeline.rangeEnd());
        assertEquals(1.0, timeline.fraction(timeline.finalDeadline().date()), 0.0);
        assertEquals(LocalDate.of(2026, 10, 8), timeline.dateAt(0.2));
    }
}
