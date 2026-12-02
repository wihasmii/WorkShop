package com.workshop.db;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

final class SqlDates {

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private SqlDates() {}

    static String formatDate(LocalDate d) {
        return d.toString();
    }

    static LocalDate parseDate(String s) {
        return LocalDate.parse(s);
    }

    static String formatTime(LocalTime t) {
        return t.format(TIME);
    }

    static LocalTime parseTime(String s) {
        return LocalTime.parse(s, TIME);
    }

    static String formatDateTime(LocalDateTime dt) {
        return dt.toString();
    }

    static LocalDateTime parseDateTime(String s) {
        return LocalDateTime.parse(s);
    }
}
