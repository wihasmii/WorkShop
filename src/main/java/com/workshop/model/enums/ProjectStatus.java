package com.workshop.model.enums;

public enum ProjectStatus {
    OPEN,
    DONE;

    public static ProjectStatus fromDb(String value) {
        return value == null ? OPEN : ProjectStatus.valueOf(value);
    }

    public String toDb() {
        return name();
    }
}
