package com.nexus.model;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

/**
 * A deadline is a stored date, or an anchor event plus offset when that link is set.
 * The anchor wins: the stored date is ignored until the link is cleared.
 */
public final class EffectiveDeadline {

    private EffectiveDeadline() {}

    public static Optional<LocalDate> resolve(
            String anchorEventId,
            Integer anchorOffsetDays,
            LocalDate fixedDeadline,
            Map<String, CalendarEvent> eventMap) {
        if (anchorEventId != null) {
            CalendarEvent event = eventMap == null ? null : eventMap.get(anchorEventId);
            if (event == null) {
                return Optional.empty();
            }
            int offset = anchorOffsetDays != null ? anchorOffsetDays : 0;
            return Optional.of(event.getEventDate().plusDays(offset));
        }
        return Optional.ofNullable(fixedDeadline);
    }
}
