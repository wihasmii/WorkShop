package com.workshop.service;

import java.time.LocalDate;

/** One dated point on a project timeline. */
public record TimelineMarker(
        Kind kind,
        String id,
        String title,
        LocalDate date,
        boolean done,
        String anchorEventId) {

    public enum Kind {
        /** The project this timeline is scoped to. */
        FINAL,
        /** Direct child project. Clicking opens that child's timeline. */
        CHILD_PROJECT,
        /** Task assigned to the scoped project. */
        TASK
    }
}
