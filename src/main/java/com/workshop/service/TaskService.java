package com.workshop.service;

import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Task orchestration: completion, work-block assignment, ordering, and observable lists for the UI.
 */
public final class TaskService {

    /** Inclusive window: today through today + this many days (15 calendar days total). */
    public static final int WORK_BLOCK_ASSIGN_WINDOW_DAYS = 14;

    /** Cap for the Tasks tab “Recently completed” list. */
    public static final int RECENTLY_COMPLETED_LIMIT = 50;

    private final TaskDAO taskDAO;
    private final RecurrenceService recurrenceService;

    private final ObservableList<Task> dailyTasks = FXCollections.observableArrayList();
    private LocalDate activeDate;
    private Function<String, Optional<LocalDate>> projectDeadlineResolver = id -> Optional.empty();

    public TaskService(TaskDAO taskDAO, RecurrenceService recurrenceService) {
        this.taskDAO = taskDAO;
        this.recurrenceService = recurrenceService;
    }

    /** Lets deadline tasks anchor to a parent project's effective date. */
    public void setProjectDeadlineResolver(Function<String, Optional<LocalDate>> resolver) {
        this.projectDeadlineResolver = resolver != null ? resolver : id -> Optional.empty();
    }

    /** Tasks that apply on {@code date} (open, recurrence rules applied). */
    public List<Task> getTasksForDate(LocalDate date) {
        return recurrenceService.getTasksForDate(date);
    }

    /**
     * Due tasks for planning on {@code viewDate}: recurrence matches and the task is not reserved for an
     * upcoming work-block assignment on or after {@code viewDate} (see {@link #isReservedForWorkBlock}).
     */
    public List<Task> getDueTasksForDate(LocalDate viewDate) {
        return getTasksForDate(viewDate).stream().filter(t -> !isReservedForWorkBlock(t, viewDate)).toList();
    }

    /**
     * Task is assigned to a work block on {@code blockDate} and should appear in the assigned list (not due
     * lists) for every {@code viewDate} from today through {@code blockDate}, inclusive.
     */
    static boolean isReservedForWorkBlock(Task task, LocalDate viewDate) {
        return task.getAssignedSlotId().isPresent()
                && task.getAssignedDate().map(blockDate -> !viewDate.isAfter(blockDate)).orElse(false);
    }

    public ObservableList<Task> getDailyTasks() {
        return dailyTasks;
    }

    public Optional<LocalDate> getActiveDate() {
        return Optional.ofNullable(activeDate);
    }

    public void setActiveDate(LocalDate date) {
        this.activeDate = date;
        refreshTasksForDate();
    }

    public void refreshTasksForDate() {
        if (activeDate == null) {
            dailyTasks.clear();
            return;
        }
        dailyTasks.setAll(getDueTasksForDate(activeDate));
    }

    /** Call after an anchor event changes so event-anchored tasks recompute against the DB. */
    public void notifyAnchoredTasksChanged(String eventId) {
        refreshTasksForDate();
    }

    public void completeTask(String taskId, LocalDate completionDate) {
        try {
            Task task =
                    taskDAO.findById(taskId).orElseThrow(() -> new ServiceException("Unknown task: " + taskId));
            // One-shots: status DONE; recurring templates: last_completed only.
            if (task.getHorizon().isRecurringTemplate()) {
                taskDAO.setLastCompleted(taskId, completionDate);
            } else {
                taskDAO.updateStatus(taskId, TaskStatus.DONE);
                taskDAO.setLastCompleted(taskId, completionDate);
            }
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to complete task", e);
        }
    }

    public void assignToWorkBlock(String taskId, String slotId, LocalDate date) {
        validateWorkBlockAssignDate(date);
        try {
            taskDAO.updateWorkBlockAssignment(taskId, slotId, date);
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to assign task to work block", e);
        }
    }

    /** Assignment dates must be today through the next two weeks (inclusive). */
    public static void validateWorkBlockAssignDate(LocalDate date) {
        if (date == null) {
            throw new ServiceException("Assignment date is required");
        }
        LocalDate today = LocalDate.now();
        LocalDate last = today.plusDays(WORK_BLOCK_ASSIGN_WINDOW_DAYS);
        if (date.isBefore(today) || date.isAfter(last)) {
            throw new ServiceException(
                    "Assignment date must be between "
                            + today
                            + " and "
                            + last
                            + " (next two weeks).");
        }
    }

    public void clearWorkBlockAssignment(String taskId) {
        try {
            taskDAO.clearWorkBlockAssignment(taskId);
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to clear work block assignment", e);
        }
    }

    public void reorderTasks(Horizon horizon, List<Task> newOrder) {
        try {
            for (int i = 0; i < newOrder.size(); i++) {
                taskDAO.updatePriorityOrder(newOrder.get(i).getId(), i);
            }
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to reorder tasks", e);
        }
    }

    /** Moves a task within its horizon ordering ({@code delta} -1 = up, +1 = down). */
    public void moveWithinHorizon(Horizon horizon, Task task, int delta) {
        try {
            List<Task> row = taskDAO.findByHorizon(horizon);
            int idx = -1;
            for (int i = 0; i < row.size(); i++) {
                if (row.get(i).getId().equals(task.getId())) {
                    idx = i;
                    break;
                }
            }
            if (idx < 0) {
                return;
            }
            int nIdx = idx + delta;
            if (nIdx < 0 || nIdx >= row.size()) {
                return;
            }
            Collections.swap(row, idx, nIdx);
            reorderTasks(horizon, row);
        } catch (SQLException e) {
            throw new ServiceException("Failed to move task within horizon", e);
        }
    }

    /** All task rows (including completed one-shots). Prefer {@link #listCatalogTasks()} for the Tasks tab. */
    public List<Task> listAllTasks() {
        try {
            return taskDAO.findAll();
        } catch (SQLException e) {
            throw new ServiceException("Failed to list tasks", e);
        }
    }

    /**
     * Tasks catalog: open work plus recurring templates. Completed one-shots ({@link Horizon#isOneShot()})
     * are excluded — see {@link #listRecentlyCompleted()}.
     */
    public List<Task> listCatalogTasks() {
        return listAllTasks().stream().filter(t -> !isCompletedOneShot(t)).toList();
    }

    /** Unscoped catalog tasks (no project). Completed one-shots stay in Recently completed. */
    public List<Task> listMiscellaneousTasks() {
        return listCatalogTasks().stream().filter(t -> t.getProjectId().isEmpty()).toList();
    }

    /** Every task assigned to the project, including completed ones. */
    public List<Task> listTasksInProject(String projectId) {
        if (projectId == null || projectId.isBlank()) {
            return List.of();
        }
        return listAllTasks().stream()
                .filter(t -> projectId.equals(t.getProjectId().orElse(null)))
                .toList();
    }

    /**
     * Recently completed miscellaneous one-shots, newest first (capped).
     * Completed tasks that belong to a project stay on that project.
     */
    public List<Task> listRecentlyCompleted() {
        return listRecentlyCompleted(RECENTLY_COMPLETED_LIMIT);
    }

    public List<Task> listRecentlyCompleted(int limit) {
        try {
            return taskDAO.findRecentlyCompletedOneShots(limit);
        } catch (SQLException e) {
            throw new ServiceException("Failed to list recently completed tasks", e);
        }
    }

    static boolean isCompletedOneShot(Task task) {
        return task.getStatus() == TaskStatus.DONE && task.getHorizon().isOneShot();
    }

    /**
     * Creates a task row. Blank strings are treated as null for optional fields.
     * An event-anchored call to this helper still requires {@code anchorEventId}.
     * A fixed deadline is saved through {@link #insertTask}.
     */
    public String createTask(
            String title,
            Horizon horizon,
            Priority priority,
            String rrule,
            String anchorEventId,
            Integer anchorOffsetDays) {
        if (title == null || title.isBlank()) {
            throw new ServiceException("Task title is required");
        }
        if (horizon == Horizon.EVENT_ANCHORED && (anchorEventId == null || anchorEventId.isBlank())) {
            throw new ServiceException("Event-anchored tasks require an anchor event");
        }
        try {
            String id = UUID.randomUUID().toString();
            String anchor = blankToNull(anchorEventId);
            Integer off = anchorOffsetDays;
            Task task =
                    new Task(
                            id,
                            title.strip(),
                            TaskStatus.OPEN,
                            horizon,
                            priority,
                            null,
                            blankToNull(rrule),
                            null,
                            anchor,
                            off,
                            null,
                            null,
                            LocalDateTime.now());
            validateAndNormalize(task);
            taskDAO.insert(task);
            refreshTasksForDate();
            return id;
        } catch (SQLException e) {
            throw new ServiceException("Failed to create task", e);
        }
    }

    /** Inserts a fully-built task row (e.g. from the task dialog). */
    public void insertTask(Task task) {
        validateAndNormalize(task);
        try {
            taskDAO.insert(task);
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to insert task", e);
        }
    }

    /**
     * Moves a deadline. An anchored task keeps its event and changes the offset.
     * A fixed deadline is stored directly.
     */
    public void setEffectiveDeadline(String taskId, LocalDate deadline) {
        if (deadline == null) {
            throw new ServiceException("Deadline is required");
        }
        try {
            Task task =
                    taskDAO.findById(taskId)
                            .orElseThrow(() -> new ServiceException("Unknown task: " + taskId));
            if (task.getHorizon() != Horizon.EVENT_ANCHORED) {
                throw new ServiceException("Only deadline tasks have a date to move.");
            }
            if (task.getAnchorEventId().isPresent()) {
                String anchorId = task.getAnchorEventId().orElseThrow();
                CalendarEvent event =
                        recurrenceService
                                .findEvent(anchorId)
                                .orElseThrow(() -> new ServiceException("Anchor event was not found."));
                task.setAnchorOffsetDays(ProjectTimeline.offsetDays(event.getEventDate(), deadline));
            } else if (task.getAnchorProjectId().isPresent()) {
                // Offset is refreshed relative to the parent project's current effective date via
                // normalizeDeadline on update; store desired date temporarily then normalize.
                task.setDeadline(deadline);
                task.setAnchorOffsetDays(null);
            } else if (task.getDeadline().isPresent()) {
                task.setDeadline(deadline);
            } else {
                throw new ServiceException("This task has no deadline to move.");
            }
            updateTask(task);
        } catch (SQLException e) {
            throw new ServiceException("Failed to move task deadline", e);
        }
    }

    public void updateTask(Task task) {
        validateAndNormalize(task);
        try {
            taskDAO.update(task);
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to update task", e);
        }
    }

    private void validateAndNormalize(Task task) {
        if (task.getProjectId().isPresent()
                && task.getHorizon() != Horizon.BACKLOG
                && task.getHorizon() != Horizon.EVENT_ANCHORED) {
            throw new ServiceException(
                    "Tasks in a project must be backlog or have a deadline. They do not repeat.");
        }
        normalizeHorizonFields(task);
        normalizeDeadline(task);
        if (task.getHorizon() == Horizon.WEEKLY_SCHEDULE
                && WeeklyScheduleRrule.parseWeekdays(task.getRrule().orElse(null)).isEmpty()) {
            throw new ServiceException("Weekly schedule tasks require at least one weekday");
        }
    }

    /**
     * Clears or regenerates internal {@code rrule} from horizon rules. Weekly schedule keeps BYDAY encoding
     * only; other horizons store {@code null}.
     */
    static void normalizeHorizonFields(Task task) {
        switch (task.getHorizon()) {
            case WEEKLY_SCHEDULE -> {
                task.setAnchorEventId(null);
                task.setAnchorProjectId(null);
                task.setAnchorOffsetDays(null);
                task.setDeadline(null);
                Set<DayOfWeek> days = WeeklyScheduleRrule.parseWeekdays(task.getRrule().orElse(null));
                if (!days.isEmpty()) {
                    task.setRrule(WeeklyScheduleRrule.format(days));
                }
            }
            case EVENT_ANCHORED -> task.setRrule(null);
            case DAILY, WEEKLY_BACKLOG, BACKLOG -> {
                task.setRrule(null);
                task.setAnchorEventId(null);
                task.setAnchorProjectId(null);
                task.setAnchorOffsetDays(null);
                task.setDeadline(null);
            }
        }
    }

    /** Anchor plus offset, or a stored date. Anchors and stored dates are not kept together. */
    private void normalizeDeadline(Task task) {
        if (task.getHorizon() != Horizon.EVENT_ANCHORED) {
            return;
        }
        if (task.getAnchorEventId().isPresent() && task.getAnchorProjectId().isPresent()) {
            throw new ServiceException("A deadline can anchor to an event or a parent project, not both.");
        }
        if (task.getAnchorEventId().isPresent()) {
            String anchorId = task.getAnchorEventId().orElseThrow();
            CalendarEvent event =
                    recurrenceService
                            .findEvent(anchorId)
                            .orElseThrow(() -> new ServiceException("Anchor event was not found."));
            if (task.getAnchorOffsetDays().isEmpty()) {
                int offset =
                        task.getDeadline()
                                .map(date -> ProjectTimeline.offsetDays(event.getEventDate(), date))
                                .orElse(0);
                task.setAnchorOffsetDays(offset);
            }
            task.setDeadline(null);
            task.setAnchorProjectId(null);
            return;
        }
        if (task.getAnchorProjectId().isPresent()) {
            String projectId = task.getAnchorProjectId().orElseThrow();
            if (projectDeadlineResolver == null) {
                throw new ServiceException("Parent project anchors require a project deadline resolver.");
            }
            LocalDate parentDate =
                    projectDeadlineResolver
                            .apply(projectId)
                            .orElseThrow(
                                    () ->
                                            new ServiceException(
                                                    "Parent project has no deadline to anchor to."));
            if (task.getAnchorOffsetDays().isEmpty()) {
                int offset =
                        task.getDeadline()
                                .map(date -> ProjectTimeline.offsetDays(parentDate, date))
                                .orElse(0);
                task.setAnchorOffsetDays(offset);
            }
            task.setDeadline(null);
            task.setAnchorEventId(null);
            return;
        }
        task.setAnchorOffsetDays(null);
        if (task.getDeadline().isEmpty()) {
            throw new ServiceException("A deadline date is required.");
        }
    }

    public void deleteTask(String taskId) {
        try {
            taskDAO.delete(taskId);
            refreshTasksForDate();
        } catch (SQLException e) {
            throw new ServiceException("Failed to delete task", e);
        }
    }

    private static String blankToNull(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return s.strip();
    }
}
