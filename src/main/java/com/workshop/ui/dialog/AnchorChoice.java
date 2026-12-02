package com.workshop.ui.dialog;

import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Event or parent-project target in the anchored-deadline picker. */
public final class AnchorChoice {

    private final CalendarEvent event;
    private final Project project;
    private final LocalDate projectDeadline;

    private AnchorChoice(CalendarEvent event, Project project, LocalDate projectDeadline) {
        this.event = event;
        this.project = project;
        this.projectDeadline = projectDeadline;
    }

    public static AnchorChoice ofEvent(CalendarEvent event) {
        return new AnchorChoice(Objects.requireNonNull(event), null, null);
    }

    public static AnchorChoice ofProject(Project project, LocalDate deadline) {
        return new AnchorChoice(null, Objects.requireNonNull(project), Objects.requireNonNull(deadline));
    }

    public boolean isProject() {
        return project != null;
    }

    public Optional<CalendarEvent> event() {
        return Optional.ofNullable(event);
    }

    public Optional<Project> project() {
        return Optional.ofNullable(project);
    }

    public LocalDate anchorDate() {
        if (event != null) {
            return event.getEventDate();
        }
        return projectDeadline;
    }

    public String title() {
        if (event != null) {
            return event.getTitle();
        }
        return project.getTitle() + " (parent project)";
    }

    public String id() {
        return event != null ? event.getId() : project.getId();
    }

    @Override
    public String toString() {
        return title() + " — " + anchorDate();
    }
}
