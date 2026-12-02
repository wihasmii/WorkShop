package com.workshop.model;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * A deadline is a stored date, or an anchor (event or parent project) plus offset when linked.
 * An anchor wins: the stored date is ignored until the link is cleared.
 */
public final class EffectiveDeadline {

    private EffectiveDeadline() {}

    public static Optional<LocalDate> resolve(
            String anchorEventId,
            Integer anchorOffsetDays,
            LocalDate fixedDeadline,
            Map<String, CalendarEvent> eventMap) {
        return resolve(anchorEventId, null, anchorOffsetDays, fixedDeadline, eventMap, id -> Optional.empty());
    }

    public static Optional<LocalDate> resolve(
            String anchorEventId,
            String anchorProjectId,
            Integer anchorOffsetDays,
            LocalDate fixedDeadline,
            Map<String, CalendarEvent> eventMap,
            Function<String, Optional<LocalDate>> projectDeadlineFn) {
        int offset = anchorOffsetDays != null ? anchorOffsetDays : 0;
        if (anchorEventId != null) {
            CalendarEvent event = eventMap == null ? null : eventMap.get(anchorEventId);
            if (event == null) {
                return Optional.empty();
            }
            return Optional.of(event.getEventDate().plusDays(offset));
        }
        if (anchorProjectId != null) {
            return projectDeadlineFn.apply(anchorProjectId).map(d -> d.plusDays(offset));
        }
        return Optional.ofNullable(fixedDeadline);
    }

    /** Human-readable offset, e.g. "3 days before Dentist" or "on the same day as Project X". */
    public static String describeOffset(int offsetDays, String anchorTitle) {
        String title = anchorTitle == null || anchorTitle.isBlank() ? "anchor" : anchorTitle;
        if (offsetDays == 0) {
            return "on the same day as " + title;
        }
        if (offsetDays < 0) {
            int n = -offsetDays;
            return n + (n == 1 ? " day before " : " days before ") + title;
        }
        return offsetDays + (offsetDays == 1 ? " day after " : " days after ") + title;
    }
}
