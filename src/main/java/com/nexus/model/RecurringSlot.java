package com.nexus.model;

import java.time.LocalTime;
import java.util.Objects;

public final class RecurringSlot {

    private final String id;
    private String title;
    /** 1 = Monday … 7 = Sunday (matches SQLite column) */
    private int dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private boolean workBlock;

    public RecurringSlot(
            String id,
            String title,
            int dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            boolean workBlock) {
        this.id = Objects.requireNonNull(id, "id");
        this.title = Objects.requireNonNull(title, "title");
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new IllegalArgumentException("dayOfWeek must be 1–7");
        }
        this.dayOfWeek = dayOfWeek;
        this.startTime = Objects.requireNonNull(startTime, "startTime");
        this.endTime = Objects.requireNonNull(endTime, "endTime");
        this.workBlock = workBlock;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = Objects.requireNonNull(title, "title");
    }

    public int getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(int dayOfWeek) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new IllegalArgumentException("dayOfWeek must be 1–7");
        }
        this.dayOfWeek = dayOfWeek;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = Objects.requireNonNull(startTime, "startTime");
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = Objects.requireNonNull(endTime, "endTime");
    }

    public boolean isWorkBlock() {
        return workBlock;
    }

    public void setWorkBlock(boolean workBlock) {
        this.workBlock = workBlock;
    }
}
