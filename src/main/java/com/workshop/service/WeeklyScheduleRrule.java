package com.workshop.service;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Internal storage for {@link com.workshop.model.enums.Horizon#WEEKLY_SCHEDULE}: encodes selected weekdays as
 * {@code FREQ=WEEKLY;BYDAY=MO,TU,...}. Not shown as free-text RRULE in the UI.
 */
public final class WeeklyScheduleRrule {

    private static final Pattern BYDAY = Pattern.compile("BYDAY=([^;]+)", Pattern.CASE_INSENSITIVE);

    private static final List<DayOfWeek> WEEK_ORDER =
            List.of(
                    DayOfWeek.MONDAY,
                    DayOfWeek.TUESDAY,
                    DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY,
                    DayOfWeek.FRIDAY,
                    DayOfWeek.SATURDAY,
                    DayOfWeek.SUNDAY);

    private WeeklyScheduleRrule() {}

    /** Builds canonical internal RRULE from selected weekdays (Mon→Sun order). */
    public static String format(Set<DayOfWeek> days) {
        if (days == null || days.isEmpty()) {
            throw new IllegalArgumentException("At least one weekday is required");
        }
        String byday =
                WEEK_ORDER.stream()
                        .filter(days::contains)
                        .map(WeeklyScheduleRrule::toToken)
                        .collect(Collectors.joining(","));
        return "FREQ=WEEKLY;BYDAY=" + byday;
    }

    /** Parses BYDAY tokens from an internal (or legacy) RRULE. Empty if none. */
    public static Set<DayOfWeek> parseWeekdays(String rrule) {
        EnumSet<DayOfWeek> set = EnumSet.noneOf(DayOfWeek.class);
        if (rrule == null) {
            return set;
        }
        Matcher m = BYDAY.matcher(rrule);
        if (!m.find()) {
            return set;
        }
        for (String token : m.group(1).trim().split(",")) {
            parseSingleDay(token.trim()).ifPresent(set::add);
        }
        return set;
    }

    /** Short labels for tables, e.g. {@code Mo,We,Fr}. */
    public static String displayWeekdays(String rrule) {
        Set<DayOfWeek> days = parseWeekdays(rrule);
        if (days.isEmpty()) {
            return "";
        }
        return WEEK_ORDER.stream()
                .filter(days::contains)
                .map(d -> d.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()))
                .collect(Collectors.joining(","));
    }

    public static List<DayOfWeek> weekOrder() {
        return WEEK_ORDER;
    }

    private static String toToken(DayOfWeek d) {
        return switch (d) {
            case MONDAY -> "MO";
            case TUESDAY -> "TU";
            case WEDNESDAY -> "WE";
            case THURSDAY -> "TH";
            case FRIDAY -> "FR";
            case SATURDAY -> "SA";
            case SUNDAY -> "SU";
        };
    }

    private static Optional<DayOfWeek> parseSingleDay(String token) {
        if (token.isEmpty()) {
            return Optional.empty();
        }
        String t =
                token.length() >= 2
                        ? token.substring(0, 2).toUpperCase(Locale.ROOT)
                        : token.toUpperCase(Locale.ROOT);
        return switch (t) {
            case "MO" -> Optional.of(DayOfWeek.MONDAY);
            case "TU" -> Optional.of(DayOfWeek.TUESDAY);
            case "WE" -> Optional.of(DayOfWeek.WEDNESDAY);
            case "TH" -> Optional.of(DayOfWeek.THURSDAY);
            case "FR" -> Optional.of(DayOfWeek.FRIDAY);
            case "SA" -> Optional.of(DayOfWeek.SATURDAY);
            case "SU" -> Optional.of(DayOfWeek.SUNDAY);
            default -> Optional.empty();
        };
    }
}
