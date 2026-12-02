package com.workshop.service;

import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;
import com.workshop.model.Task;
import com.workshop.model.enums.ProjectStatus;
import com.workshop.model.enums.TaskStatus;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One level of a project timeline: this project's deadline, its direct child deadlines, and its own
 * tasks. Nested timelines are not expanded here; the UI opens a child by building that child's timeline.
 */
public record ProjectTimeline(
        String projectId,
        String title,
        LocalDate rangeStart,
        LocalDate rangeEnd,
        TimelineMarker finalDeadline,
        List<TimelineMarker> markers) {

    /** Spinner and drag share this limit so a dragged offset survives a later form save. */
    public static final int MIN_OFFSET_DAYS = -3650;

    public static final int MAX_OFFSET_DAYS = 3650;

    /**
     * Days from an anchor event date to a deadline, clamped to the form offset range.
     */
    public static int offsetDays(LocalDate anchorDate, LocalDate deadline) {
        long days = ChronoUnit.DAYS.between(anchorDate, deadline);
        if (days > MAX_OFFSET_DAYS) {
            return MAX_OFFSET_DAYS;
        }
        if (days < MIN_OFFSET_DAYS) {
            return MIN_OFFSET_DAYS;
        }
        return (int) days;
    }

    /** Position of {@code date} on the axis. A single-day range sits at the right edge. */
    public double fraction(LocalDate date) {
        long span = ChronoUnit.DAYS.between(rangeStart, rangeEnd);
        if (span <= 0) {
            return 1.0;
        }
        long days = ChronoUnit.DAYS.between(rangeStart, date);
        if (days <= 0) {
            return 0.0;
        }
        if (days >= span) {
            return 1.0;
        }
        return days / (double) span;
    }

    /** Date under a fraction of the axis, clamped to the range. */
    public LocalDate dateAt(double fraction) {
        double clamped = Math.max(0.0, Math.min(1.0, fraction));
        long span = ChronoUnit.DAYS.between(rangeStart, rangeEnd);
        if (span <= 0) {
            return rangeEnd;
        }
        long days = Math.round(clamped * span);
        return rangeStart.plusDays(days);
    }

    /**
     * Builds a timeline when {@code project} has an effective deadline. Backlog projects yield empty.
     * {@code directChildren} and {@code tasksInProject} are this level only.
     */
    public static Optional<ProjectTimeline> compose(
            Project project,
            List<Project> directChildren,
            List<Task> tasksInProject,
            Map<String, CalendarEvent> events,
            LocalDate today) {
        Optional<LocalDate> projectDeadline = project.effectiveDeadline(events);
        if (projectDeadline.isEmpty()) {
            return Optional.empty();
        }
        String anchorId = project.getAnchorEventId().orElse(null);
        LocalDate earliest = projectDeadline.get();
        LocalDate latest = projectDeadline.get();
        List<TimelineMarker> markers = new ArrayList<>();
        for (Project child : directChildren) {
            Optional<LocalDate> deadline = child.effectiveDeadline(events);
            if (deadline.isEmpty()) {
                continue;
            }
            markers.add(
                    marker(
                            TimelineMarker.Kind.CHILD_PROJECT,
                            child.getId(),
                            child.getTitle(),
                            deadline.get(),
                            child.getStatus() == ProjectStatus.DONE,
                            child.getAnchorEventId().orElse(null)));
            earliest = min(earliest, deadline.get());
            latest = max(latest, deadline.get());
        }
        for (Task task : tasksInProject) {
            Optional<LocalDate> deadline = task.effectiveDeadline(events);
            if (deadline.isEmpty()) {
                continue;
            }
            markers.add(
                    marker(
                            TimelineMarker.Kind.TASK,
                            task.getId(),
                            task.getTitle(),
                            deadline.get(),
                            task.getStatus() == TaskStatus.DONE,
                            task.getAnchorEventId().orElse(null)));
            earliest = min(earliest, deadline.get());
            latest = max(latest, deadline.get());
        }
        markers.sort(Comparator.comparing(TimelineMarker::date).thenComparing(TimelineMarker::title));
        LocalDate start = today.isBefore(earliest) ? today : earliest;
        TimelineMarker finalDeadline =
                marker(
                        TimelineMarker.Kind.FINAL,
                        project.getId(),
                        project.getTitle(),
                        projectDeadline.get(),
                        project.getStatus() == ProjectStatus.DONE,
                        anchorId);
        return Optional.of(
                new ProjectTimeline(project.getId(), project.getTitle(), start, latest, finalDeadline, List.copyOf(markers)));
    }

    private static TimelineMarker marker(
            TimelineMarker.Kind kind, String id, String title, LocalDate date, boolean done, String anchorEventId) {
        return new TimelineMarker(kind, id, title, date, done, anchorEventId);
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }
}
