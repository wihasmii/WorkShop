package com.workshop.ui.support;

import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

import java.util.Objects;
import java.util.Optional;

/** Horizon and priority Unicode icons for list/table cells (v2.2). */
public final class UiIcons {

    public static final String GLYPH_RECURRING = "↻";
    public static final String GLYPH_EVENT_ANCHORED = "⊘";
    public static final String GLYPH_DEADLINE = "◆";
    public static final String GLYPH_BACKLOG = "○";
    public static final String GLYPH_PRIORITY = "!";

    private UiIcons() {}

    public static String horizonGlyph(Horizon horizon) {
        Objects.requireNonNull(horizon, "horizon");
        return switch (horizon) {
            case BACKLOG -> GLYPH_BACKLOG;
            case DAILY, WEEKLY_BACKLOG, WEEKLY_SCHEDULE -> GLYPH_RECURRING;
            case EVENT_ANCHORED -> GLYPH_DEADLINE;
        };
    }

    /** Event-anchored deadlines keep {@link #GLYPH_EVENT_ANCHORED}. A fixed date uses {@link #GLYPH_DEADLINE}. */
    public static String horizonGlyph(Task task) {
        Objects.requireNonNull(task, "task");
        if (task.getHorizon() == Horizon.EVENT_ANCHORED && task.getAnchorEventId().isPresent()) {
            return GLYPH_EVENT_ANCHORED;
        }
        return horizonGlyph(task.getHorizon());
    }

    public static String horizonLabel(Horizon horizon) {
        Objects.requireNonNull(horizon, "horizon");
        return switch (horizon) {
            case BACKLOG -> "Backlog";
            case DAILY -> "Daily";
            case WEEKLY_BACKLOG -> "Weekly";
            case WEEKLY_SCHEDULE -> "Weekly schedule";
            case EVENT_ANCHORED -> "Deadline";
        };
    }

    public static String horizonLabel(Task task) {
        Objects.requireNonNull(task, "task");
        if (task.getHorizon() == Horizon.EVENT_ANCHORED && task.getAnchorEventId().isPresent()) {
            return "Event-anchored";
        }
        return horizonLabel(task.getHorizon());
    }

    public static Optional<String> priorityGlyph(Priority priority) {
        Objects.requireNonNull(priority, "priority");
        return switch (priority) {
            case HIGH, MEDIUM -> Optional.of(GLYPH_PRIORITY);
            case LOW -> Optional.empty();
        };
    }

    public static Label horizonIcon(Horizon horizon) {
        return horizonIcon(horizonGlyph(horizon), horizonLabel(horizon) + " (" + horizon.name() + ")");
    }

    public static Label horizonIcon(Task task) {
        return horizonIcon(horizonGlyph(task), horizonLabel(task));
    }

    private static Label horizonIcon(String glyph, String tip) {
        Label icon = new Label(glyph);
        icon.getStyleClass().add("task-icon");
        icon.getStyleClass().add("horizon-icon");
        Tooltip.install(icon, new Tooltip(tip));
        return icon;
    }

    public static Optional<Label> priorityIcon(Priority priority) {
        Optional<String> glyph = priorityGlyph(priority);
        if (glyph.isEmpty()) {
            return Optional.empty();
        }
        Label icon = new Label(glyph.get());
        icon.getStyleClass().add("task-icon");
        if (priority == Priority.HIGH) {
            icon.getStyleClass().add("priority-icon-high");
        } else if (priority == Priority.MEDIUM) {
            icon.getStyleClass().add("priority-icon-medium");
        }
        Tooltip.install(icon, new Tooltip(priority.name()));
        return Optional.of(icon);
    }

    /** Icon cluster after the title in Home task list cells. */
    public static Node taskTrailingIcons(Task task) {
        Objects.requireNonNull(task, "task");
        HBox box = new HBox(4);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("task-icon-row");
        box.getChildren().add(horizonIcon(task));
        priorityIcon(task.getPriority()).ifPresent(box.getChildren()::add);
        return box;
    }
}
