package com.workshop.model.enums;

import java.util.Objects;
import java.util.Optional;

/**
 * Cool project colors. Reds, oranges, and yellows stay reserved for priority marks.
 * Pink and magenta are included because they stay distinct from those marks.
 */
public enum ProjectColor {
    EMERALD("Emerald", "project-color-emerald"),
    TEAL("Teal", "project-color-teal"),
    CYAN("Cyan", "project-color-cyan"),
    SKY("Sky", "project-color-sky"),
    BLUE("Blue", "project-color-blue"),
    INDIGO("Indigo", "project-color-indigo"),
    VIOLET("Violet", "project-color-violet"),
    MAGENTA("Magenta", "project-color-magenta"),
    PINK("Pink", "project-color-pink");

    private final String label;
    private final String styleClass;

    ProjectColor(String label, String styleClass) {
        this.label = label;
        this.styleClass = styleClass;
    }

    public String label() {
        return label;
    }

    public String styleClass() {
        return styleClass;
    }

    public String toDb() {
        return name();
    }

    public static Optional<ProjectColor> fromDb(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        if ("FOREST".equals(value) || "GREEN".equals(value)) {
            return Optional.of(EMERALD);
        }
        return Optional.of(ProjectColor.valueOf(value));
    }

    /** Stable color when a root has not chosen one yet. */
    public static ProjectColor fallback(String projectId) {
        Objects.requireNonNull(projectId, "projectId");
        ProjectColor[] values = values();
        return values[Math.floorMod(projectId.hashCode(), values.length)];
    }
}
