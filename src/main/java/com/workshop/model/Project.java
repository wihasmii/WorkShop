package com.workshop.model;

import com.workshop.model.enums.ProjectColor;
import com.workshop.model.enums.ProjectStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Container for nested projects and tasks. Timing is backlog or event-anchored (no recurrence). */
public final class Project {

    private final String id;
    private String title;
    private String notes;
    private String parentProjectId;
    private String anchorEventId;
    private Integer anchorOffsetDays;
    private LocalDate deadline;
    private ProjectStatus status;
    private Integer sortOrder;
    private ProjectColor color;
    private String anchorProjectId;
    private LocalDateTime createdAt;

    public Project(
            String id,
            String title,
            String notes,
            String parentProjectId,
            String anchorEventId,
            Integer anchorOffsetDays,
            ProjectStatus status,
            Integer sortOrder,
            LocalDateTime createdAt) {
        this(id, title, notes, parentProjectId, anchorEventId, anchorOffsetDays, null, status, sortOrder, createdAt);
    }

    public Project(
            String id,
            String title,
            String notes,
            String parentProjectId,
            String anchorEventId,
            Integer anchorOffsetDays,
            LocalDate deadline,
            ProjectStatus status,
            Integer sortOrder,
            LocalDateTime createdAt) {
        this(
                id,
                title,
                notes,
                parentProjectId,
                anchorEventId,
                anchorOffsetDays,
                deadline,
                status,
                sortOrder,
                null,
                createdAt);
    }

    public Project(
            String id,
            String title,
            String notes,
            String parentProjectId,
            String anchorEventId,
            Integer anchorOffsetDays,
            LocalDate deadline,
            ProjectStatus status,
            Integer sortOrder,
            ProjectColor color,
            LocalDateTime createdAt) {
        this(
                id,
                title,
                notes,
                parentProjectId,
                anchorEventId,
                anchorOffsetDays,
                deadline,
                status,
                sortOrder,
                color,
                null,
                createdAt);
    }

    public Project(
            String id,
            String title,
            String notes,
            String parentProjectId,
            String anchorEventId,
            Integer anchorOffsetDays,
            LocalDate deadline,
            ProjectStatus status,
            Integer sortOrder,
            ProjectColor color,
            String anchorProjectId,
            LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.title = Objects.requireNonNull(title, "title");
        this.notes = notes;
        this.parentProjectId = parentProjectId;
        this.anchorEventId = anchorEventId;
        this.anchorOffsetDays = anchorOffsetDays;
        this.deadline = deadline;
        this.status = Objects.requireNonNull(status, "status");
        this.sortOrder = sortOrder;
        this.color = color;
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

    public Optional<String> getNotes() {
        return Optional.ofNullable(notes);
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Optional<String> getParentProjectId() {
        return Optional.ofNullable(parentProjectId);
    }

    public void setParentProjectId(String parentProjectId) {
        this.parentProjectId = parentProjectId;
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

    public Optional<LocalDate> getDeadline() {
        return Optional.ofNullable(deadline);
    }

    public void setDeadline(LocalDate deadline) {
        this.deadline = deadline;
    }

    public Optional<ProjectColor> getColor() {
        return Optional.ofNullable(color);
    }

    public void setColor(ProjectColor color) {
        this.color = color;
    }

    public Optional<String> getAnchorProjectId() {
        return Optional.ofNullable(anchorProjectId);
    }

    public void setAnchorProjectId(String anchorProjectId) {
        this.anchorProjectId = anchorProjectId;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public void setStatus(ProjectStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    public Optional<Integer> getSortOrder() {
        return Optional.ofNullable(sortOrder);
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }
}
