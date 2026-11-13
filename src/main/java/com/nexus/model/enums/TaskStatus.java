package com.nexus.model.enums;

public enum TaskStatus {
    OPEN,
    DONE;

    public static TaskStatus fromDb(String value) {
        return value == null ? OPEN : TaskStatus.valueOf(value);
    }

    public String toDb() {
        return name();
    }
}
