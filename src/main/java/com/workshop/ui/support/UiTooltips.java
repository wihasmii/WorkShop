package com.workshop.ui.support;

import com.workshop.model.CalendarEvent;
import com.workshop.model.RecurringSlot;
import com.workshop.model.Task;

import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Hover tooltip text builders for tasks, events, and work blocks (v2.2). */
public final class UiTooltips {

    public static final Duration SHOW_DELAY = Duration.millis(400);
    private static final int NOTES_MAX = 200;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private UiTooltips() {}

    public static String forTask(Task task, Map<String, CalendarEvent> eventMap) {
        Objects.requireNonNull(task, "task");
        List<String> lines = new ArrayList<>();
        lines.add(task.getTitle());
        lines.add("Horizon: " + task.getHorizon().name());
        lines.add("Priority: " + task.getPriority().name());
        if (eventMap != null) {
            task.effectiveDeadline(eventMap).ifPresent(d -> lines.add("Deadline: " + d));
        }
        task.getNotes()
                .map(String::strip)
                .filter(n -> !n.isEmpty())
                .ifPresent(n -> lines.add("Notes: " + truncate(n)));
        return String.join("\n", lines);
    }

    public static String forEvent(CalendarEvent event) {
        Objects.requireNonNull(event, "event");
        List<String> lines = new ArrayList<>();
        lines.add(event.getTitle());
        lines.add(
                event.getEventDate()
                        + " "
                        + TIME.format(event.getStartTime())
                        + "–"
                        + TIME.format(event.getEndTime()));
        event.getNotes()
                .map(String::strip)
                .filter(n -> !n.isEmpty())
                .ifPresent(n -> lines.add("Notes: " + truncate(n)));
        return String.join("\n", lines);
    }

    public static String forWorkBlock(
            RecurringSlot slot, LocalDate date, List<String> assignedTitles) {
        Objects.requireNonNull(slot, "slot");
        List<String> lines = new ArrayList<>();
        lines.add(slot.getTitle());
        if (date != null) {
            lines.add(date.toString());
        }
        lines.add(formatRange(slot.getStartTime(), slot.getEndTime()));
        if (assignedTitles != null && !assignedTitles.isEmpty()) {
            String names =
                    assignedTitles.stream()
                            .filter(Objects::nonNull)
                            .map(String::strip)
                            .filter(s -> !s.isEmpty())
                            .collect(Collectors.joining(", "));
            if (!names.isEmpty()) {
                lines.add("Assigned: " + names);
            }
        }
        return String.join("\n", lines);
    }

    public static Tooltip create(String text) {
        Tooltip tip = new Tooltip(text == null ? "" : text);
        tip.setShowDelay(SHOW_DELAY);
        tip.setWrapText(true);
        tip.setMaxWidth(360);
        return tip;
    }

    public static void install(Node node, String text) {
        if (node == null || text == null || text.isBlank()) {
            return;
        }
        Tooltip.install(node, create(text));
    }

    public static void setOn(Control control, String text) {
        if (control == null) {
            return;
        }
        if (text == null || text.isBlank()) {
            control.setTooltip(null);
            return;
        }
        control.setTooltip(create(text));
    }

    static String truncate(String notes) {
        if (notes.length() <= NOTES_MAX) {
            return notes;
        }
        return notes.substring(0, NOTES_MAX - 1) + "…";
    }

    private static String formatRange(LocalTime start, LocalTime end) {
        return TIME.format(start) + "–" + TIME.format(end);
    }
}
