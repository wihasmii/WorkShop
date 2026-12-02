package com.workshop.model.enums;

public enum Priority {
    HIGH,
    MEDIUM,
    LOW;

    public static Priority fromDb(String value) {
        return value == null ? MEDIUM : Priority.valueOf(value);
    }

    public String toDb() {
        return name();
    }
}
