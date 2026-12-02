package com.workshop.model;

import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class Task {

    private final String id;
    private String title;
    private TaskStatus status;
    private Horizon horizon;
    private Priority priority;
    private Integer priorityOrder;
    private String rrule;
    private LocalDate lastCompleted;
    private String anchorEventId;
    private Integer anchorOffsetDays;
    private String assignedSlotId;
    private LocalDate assignedDate;
    private String notes;
    private String projectId;
    private LocalDate deadline;
    private String anchorProjectId;
    private LocalDateTime createdAt;

    /** Convenience constructor without notes. */
    public Task(
            String id,
            String title,
            TaskStatus status,
            Horizon horizon,
            Priority priority,
            Integer priorityOrder,
            String rrule,
            LocalDate lastCompleted,
            String anchorEventId,
            Integer anchorOffsetDays,
            String assignedSlotId,
            LocalDate assignedDate,
            LocalDateTime createdAt) {
        this(
                id,
                title,
                status,
                horizon,
                priority,
                priorityOrder,
                rrule,
                lastCompleted,
                anchorEventId,
                anchorOffsetDays,
                assignedSlotId,
                assignedDate,
                null,
                null,
                createdAt);
    }

    /** Convenience constructor without a project. */
    public Task(
            String id,
            String title,
            TaskStatus status,
            Horizon horizon,
            Priority priority,
            Integer priorityOrder,
            String rrule,
            LocalDate lastCompleted,
            String anchorEventId,
            Integer anchorOffsetDays,
            String assignedSlotId,
            LocalDate assignedDate,
            String notes,
            LocalDateTime createdAt) {
        this(
                id,
                title,
                status,
                horizon,
                priority,
                priorityOrder,
                rrule,
                lastCompleted,
                anchorEventId,
                anchorOffsetDays,
                assignedSlotId,
                assignedDate,
                notes,
                null,
                null,
                createdAt);
    }

    public Task(
            String id,
            String title,
            TaskStatus status,
            Horizon horizon,
            Priority priority,
            Integer priorityOrder,
            String rrule,
            LocalDate lastCompleted,
            String anchorEventId,
            Integer anchorOffsetDays,
            String assignedSlotId,
            LocalDate assignedDate,
            String notes,
            String projectId,
            LocalDateTime createdAt) {
        this(
                id,
                title,
                status,
                horizon,
                priority,
                priorityOrder,
                rrule,
                lastCompleted,
                anchorEventId,
                anchorOffsetDays,
                assignedSlotId,
                assignedDate,
                notes,
                projectId,
                null,
                createdAt);
    }

    public Task(
            String id,
            String title,
            TaskStatus status,
            Horizon horizon,
            Priority priority,
            Integer priorityOrder,
            String rrule,
            LocalDate lastCompleted,
            String anchorEventId,
            Integer anchorOffsetDays,
            String assignedSlotId,
            LocalDate assignedDate,
            String notes,
            String projectId,
            LocalDate deadline,
            LocalDateTime createdAt) {
        this(
                id,
                title,
                status,
                horizon,
                priority,
                priorityOrder,
                rrule,
                lastCompleted,
                anchorEventId,
                anchorOffsetDays,
                assignedSlotId,
                assignedDate,
                notes,
                projectId,
                deadline,
                null,
                createdAt);
    }

    public Task(
            String id,
            String title,
            TaskStatus status,
            Horizon horizon,
            Priority priority,
            Integer priorityOrder,
            String rrule,
            LocalDate lastCompleted,
            String anchorEventId,
            Integer anchorOffsetDays,
            String assignedSlotId,
            LocalDate assignedDate,
            String notes,
            String projectId,
            LocalDate deadline,
            String anchorProjectId,
            LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.title = Objects.requireNonNull(title, "title");
        this.status = Objects.requireNonNull(status, "status");
        this.horizon = Objects.requireNonNull(horizon, "horizon");
        this.priority = Objects.requireNonNull(priority, "priority");
        this.priorityOrder = priorityOrder;
        this.rrule = rrule;
        this.lastCompleted = lastCompleted;
        this.anchorEventId = anchorEventId;
        this.anchorOffsetDays = anchorOffsetDays;
        this.assignedSlotId = assignedSlotId;
        this.assignedDate = assignedDate;
        this.notes = notes;
        this.projectId = projectId;
        this.deadline = deadline;
        this.anchorProjectId = anchorProjectId;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    /**
     * Anchor event or parent project plus offset when linked; otherwise the stored deadline.
     */
    public Optional<LocalDate> effectiveDeadline(Map<String, CalendarEvent> eventMap) {
        return EffectiveDeadline.resolve(anchorEventId, anchorOffsetDays, deadline, eventMap);
    }

    public Optional<LocalDate> effectiveDeadline(
            Map<String, CalendarEvent> eventMap,
            java.util.function.Function<String, Optional<LocalDate>> projectDeadlineFn) {
        return EffectiveDeadline.resolve(
                anchorEventId, anchorProjectId, anchorOffsetDays, deadline, eventMap, projectDeadlineFn);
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

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    public Horizon getHorizon() {
        return horizon;
    }

    public void setHorizon(Horizon horizon) {
        this.horizon = Objects.requireNonNull(horizon, "horizon");
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = Objects.requireNonNull(priority, "priority");
    }

    public Optional<Integer> getPriorityOrder() {
        return Optional.ofNullable(priorityOrder);
    }

    public void setPriorityOrder(Integer priorityOrder) {
        this.priorityOrder = priorityOrder;
    }

    public Optional<String> getRrule() {
        return Optional.ofNullable(rrule);
    }

    public void setRrule(String rrule) {
        this.rrule = rrule;
    }

    public Optional<LocalDate> getLastCompleted() {
        return Optional.ofNullable(lastCompleted);
    }

    public void setLastCompleted(LocalDate lastCompleted) {
        this.lastCompleted = lastCompleted;
    }

    public Optional<String> getAnchorEventId() {
        return Optional.ofNullable(anchorEventId);
    }

    public void setAnchorEventId(String anchorEventId) {
        this.anchorEventId = anchorEventId;
    }

    public Optional<Integer> getAnchorOffsetDays() {
        return Optional.ofNullable(anchorOffsetDays);
    }

    public void setAnchorOffsetDays(Integer anchorOffsetDays) {
        this.anchorOffsetDays = anchorOffsetDays;
    }

    public Optional<String> getAssignedSlotId() {
        return Optional.ofNullable(assignedSlotId);
    }

    public void setAssignedSlotId(String assignedSlotId) {
        this.assignedSlotId = assignedSlotId;
    }

    public Optional<LocalDate> getAssignedDate() {
        return Optional.ofNullable(assignedDate);
    }

    public void setAssignedDate(LocalDate assignedDate) {
        this.assignedDate = assignedDate;
    }

    public Optional<String> getNotes() {
        return Optional.ofNullable(notes);
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Optional<String> getProjectId() {
        return Optional.ofNullable(projectId);
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public Optional<LocalDate> getDeadline() {
        return Optional.ofNullable(deadline);
    }

    public void setDeadline(LocalDate deadline) {
        this.deadline = deadline;
    }

    public Optional<String> getAnchorProjectId() {
        return Optional.ofNullable(anchorProjectId);
    }

    public void setAnchorProjectId(String anchorProjectId) {
        this.anchorProjectId = anchorProjectId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }
}
