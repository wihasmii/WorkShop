package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.ProjectDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;
import com.workshop.model.ProjectNode;
import com.workshop.model.Task;
import com.workshop.model.enums.ProjectColor;
import com.workshop.model.enums.ProjectStatus;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Project containers: nesting, backlog or event-anchor timing, completion gate, and progress.
 * Tasks under a project are counted by {@code tasks.project_id}; horizon rules stay in {@link TaskService}.
 */
public final class ProjectService {

    /** Root = 1, milestone = 2, sub-milestone = 3. */
    public static final int MAX_DEPTH = 3;

    private final ProjectDAO projectDAO;
    private final TaskDAO taskDAO;
    private final EventDAO eventDAO;

    public ProjectService(ProjectDAO projectDAO, TaskDAO taskDAO, EventDAO eventDAO) {
        this.projectDAO = projectDAO;
        this.taskDAO = taskDAO;
        this.eventDAO = eventDAO;
    }

    public List<Project> listAll() {
        try {
            return projectDAO.findAll();
        } catch (SQLException e) {
            throw new ServiceException("Failed to list projects", e);
        }
    }

    public List<Project> listRoots() {
        try {
            return projectDAO.findChildren(null);
        } catch (SQLException e) {
            throw new ServiceException("Failed to list projects", e);
        }
    }

    public List<Project> listChildren(String projectId) {
        requireId(projectId);
        try {
            return projectDAO.findChildren(projectId);
        } catch (SQLException e) {
            throw new ServiceException("Failed to list child projects", e);
        }
    }

    public List<ProjectNode> getTree() {
        List<ProjectNode> roots = new ArrayList<>();
        for (Project root : listRoots()) {
            roots.add(toNode(root));
        }
        return roots;
    }

    /**
     * Timeline for this project only: its deadline, direct child deadlines, and tasks assigned here.
     * Empty when the project is backlog.
     */
    public Optional<ProjectTimeline> timeline(String projectId, LocalDate today) {
        Project project = requireProject(projectId);
        if (today == null) {
            throw new ServiceException("Timeline date is required");
        }
        try {
            Map<String, CalendarEvent> events = eventDAO.findAllAsMap();
            List<Task> tasks = new ArrayList<>();
            for (Task task : taskDAO.findAll()) {
                if (projectId.equals(task.getProjectId().orElse(null))) {
                    tasks.add(task);
                }
            }
            return ProjectTimeline.compose(project, listChildren(projectId), tasks, events, today);
        } catch (SQLException e) {
            throw new ServiceException("Failed to build project timeline", e);
        }
    }

    /**
     * Moves a project deadline. An anchored project keeps its event and changes the offset.
     * A fixed deadline is stored directly.
     */
    public void setEffectiveDeadline(String projectId, LocalDate deadline) {
        if (deadline == null) {
            throw new ServiceException("Deadline is required");
        }
        Project project = requireProject(projectId);
        if (project.getAnchorEventId().isPresent()) {
            String anchorId = project.getAnchorEventId().orElseThrow();
            try {
                CalendarEvent event =
                        eventDAO.findById(anchorId)
                                .orElseThrow(() -> new ServiceException("Anchor event was not found."));
                project.setAnchorOffsetDays(ProjectTimeline.offsetDays(event.getEventDate(), deadline));
                update(project);
            } catch (SQLException e) {
                throw new ServiceException("Failed to move project deadline", e);
            }
            return;
        }
        if (project.getAnchorProjectId().isPresent()) {
            LocalDate parentDate =
                    effectiveDeadlineOf(project.getAnchorProjectId().orElseThrow())
                            .orElseThrow(
                                    () ->
                                            new ServiceException(
                                                    "Parent project has no deadline to anchor to."));
            project.setAnchorOffsetDays(ProjectTimeline.offsetDays(parentDate, deadline));
            update(project);
            return;
        }
        if (project.getDeadline().isEmpty()) {
            throw new ServiceException("Backlog projects have no deadline to move.");
        }
        project.setDeadline(deadline);
        update(project);
    }

    /** Effective deadline with event and parent-project anchors resolved. */
    public Optional<LocalDate> effectiveDeadlineOf(String projectId) {
        return effectiveDeadlineOf(projectId, new java.util.HashSet<>());
    }

    private Optional<LocalDate> effectiveDeadlineOf(String projectId, java.util.Set<String> visiting) {
        if (projectId == null || !visiting.add(projectId)) {
            return Optional.empty();
        }
        Project project = requireProject(projectId);
        Map<String, CalendarEvent> events = loadEventMap();
        return project.effectiveDeadline(events, id -> effectiveDeadlineOf(id, visiting));
    }

    private Map<String, CalendarEvent> loadEventMap() {
        try {
            return eventDAO.findAllAsMap();
        } catch (SQLException e) {
            throw new ServiceException("Failed to load events", e);
        }
    }

    /**
     * Color of the outermost project that contains {@code projectId}.
     * Nested projects do not keep their own color.
     */
    public Optional<ProjectColor> rootColor(String projectId) {
        if (projectId == null || projectId.isBlank()) {
            return Optional.empty();
        }
        try {
            Project current = requireProject(projectId);
            while (current.getParentProjectId().isPresent()) {
                current = requireProject(current.getParentProjectId().orElseThrow());
            }
            ProjectColor stored = current.getColor().orElse(null);
            return Optional.of(stored != null ? stored : ProjectColor.fallback(current.getId()));
        } catch (ServiceException e) {
            return Optional.empty();
        }
    }

    public Optional<Project> findById(String id) {
        try {
            return projectDAO.findById(id);
        } catch (SQLException e) {
            throw new ServiceException("Failed to load project", e);
        }
    }

    public Project create(
            String title,
            String notes,
            String parentProjectId,
            String anchorEventId,
            Integer anchorOffsetDays) {
        String parent = blankToNull(parentProjectId);
        if (parent != null) {
            Project parentProject = requireProject(parent);
            int childDepth = depthOf(parentProject) + 1;
            if (childDepth > MAX_DEPTH) {
                throw new ServiceException(
                        "Projects can be nested at most " + MAX_DEPTH + " levels deep.");
            }
        }
        Timing timing = normalizeTiming(anchorEventId, null, anchorOffsetDays, null);
        Project project =
                new Project(
                        UUID.randomUUID().toString(),
                        requireTitle(title),
                        blankToNull(notes),
                        parent,
                        timing.anchorEventId(),
                        timing.offsetDays(),
                        ProjectStatus.OPEN,
                        null,
                        LocalDateTime.now());
        project.setAnchorProjectId(timing.anchorProjectId());
        project.setDeadline(timing.deadline());
        if (parent == null) {
            project.setColor(nextColor());
        }
        try {
            projectDAO.insert(project);
            return project;
        } catch (SQLException e) {
            throw new ServiceException("Failed to create project", e);
        }
    }

    public void update(Project project) {
        if (project == null) {
            throw new ServiceException("Project is required");
        }
        Project existing = requireProject(project.getId());
        project.setTitle(requireTitle(project.getTitle()));
        project.setNotes(blankToNull(project.getNotes().orElse(null)));
        String parent = blankToNull(project.getParentProjectId().orElse(null));
        if (parent != null) {
            if (parent.equals(project.getId()) || isInSubtree(project.getId(), parent)) {
                throw new ServiceException("A project cannot be moved under itself.");
            }
            Project parentProject = requireProject(parent);
            int childDepth = depthOf(parentProject) + 1;
            if (childDepth > MAX_DEPTH) {
                throw new ServiceException(
                        "Projects can be nested at most " + MAX_DEPTH + " levels deep.");
            }
        }
        project.setParentProjectId(parent);
        if (parent != null) {
            project.setColor(null);
        } else if (project.getColor().isEmpty()) {
            project.setColor(ProjectColor.fallback(project.getId()));
        }
        Timing timing =
                normalizeTiming(
                        project.getAnchorEventId().orElse(null),
                        project.getAnchorProjectId().orElse(null),
                        project.getAnchorOffsetDays().orElse(null),
                        project.getDeadline().orElse(null));
        project.setAnchorEventId(timing.anchorEventId());
        project.setAnchorProjectId(timing.anchorProjectId());
        project.setAnchorOffsetDays(timing.offsetDays());
        project.setDeadline(timing.deadline());
        if (project.getStatus() == ProjectStatus.DONE && existing.getStatus() != ProjectStatus.DONE) {
            completionBlockReason(project.getId()).ifPresent(msg -> {
                throw new ServiceException(msg);
            });
        }
        try {
            projectDAO.update(project);
        } catch (SQLException e) {
            throw new ServiceException("Failed to update project", e);
        }
    }

    public void complete(String projectId) {
        completionBlockReason(projectId).ifPresent(msg -> {
            throw new ServiceException(msg);
        });
        Project project = requireProject(projectId);
        project.setStatus(ProjectStatus.DONE);
        try {
            projectDAO.update(project);
        } catch (SQLException e) {
            throw new ServiceException("Failed to complete project", e);
        }
    }

    public boolean canComplete(String projectId) {
        return completionBlockReason(projectId).isEmpty();
    }

    /** Empty when the project may be marked done. */
    public Optional<String> completionBlockReason(String projectId) {
        requireProject(projectId);
        try {
            for (Project child : projectDAO.findChildren(projectId)) {
                if (child.getStatus() != ProjectStatus.DONE) {
                    return Optional.of(
                            "\"" + child.getTitle() + "\" is still open. Finish child projects first.");
                }
            }
            int openTasks = taskDAO.countOpenTasksInProject(projectId);
            if (openTasks > 0) {
                return Optional.of(
                        openTasks == 1
                                ? "1 task in this project is still open."
                                : openTasks + " tasks in this project are still open.");
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new ServiceException("Failed to check project completion", e);
        }
    }

    /** Completed direct child projects plus completed tasks assigned to this project. */
    public ProjectProgress progress(String projectId) {
        requireProject(projectId);
        try {
            List<Project> children = projectDAO.findChildren(projectId);
            int doneChildren = 0;
            for (Project child : children) {
                if (child.getStatus() == ProjectStatus.DONE) {
                    doneChildren++;
                }
            }
            int tasks = taskDAO.countTasksInProject(projectId);
            int openTasks = taskDAO.countOpenTasksInProject(projectId);
            int doneTasks = tasks - openTasks;
            return new ProjectProgress(doneChildren + doneTasks, children.size() + tasks);
        } catch (SQLException e) {
            throw new ServiceException("Failed to compute project progress", e);
        }
    }

    public void delete(String projectId) {
        requireProject(projectId);
        try {
            if (!projectDAO.findChildren(projectId).isEmpty()) {
                throw new ServiceException("Remove child projects before deleting this project.");
            }
            if (taskDAO.countTasksInProject(projectId) > 0) {
                throw new ServiceException("Remove or unassign tasks before deleting this project.");
            }
            projectDAO.delete(projectId);
        } catch (SQLException e) {
            throw new ServiceException("Failed to delete project", e);
        }
    }

    private ProjectNode toNode(Project project) {
        List<ProjectNode> children = new ArrayList<>();
        for (Project child : listChildren(project.getId())) {
            children.add(toNode(child));
        }
        return new ProjectNode(project, List.copyOf(children));
    }

    private int depthOf(Project project) {
        int depth = 1;
        String parentId = project.getParentProjectId().orElse(null);
        while (parentId != null) {
            depth++;
            if (depth > MAX_DEPTH + 1) {
                throw new ServiceException("Project nesting is deeper than allowed.");
            }
            parentId = requireProject(parentId).getParentProjectId().orElse(null);
        }
        return depth;
    }

    /** True when {@code candidateParentId} is {@code projectId} or sits under it. */
    private boolean isInSubtree(String projectId, String candidateParentId) {
        String current = candidateParentId;
        while (current != null) {
            if (current.equals(projectId)) {
                return true;
            }
            current = requireProject(current).getParentProjectId().orElse(null);
        }
        return false;
    }

    private Timing normalizeTiming(
            String anchorEventId, String anchorProjectId, Integer offsetDays, LocalDate deadline) {
        String eventAnchor = blankToNull(anchorEventId);
        String projectAnchor = blankToNull(anchorProjectId);
        if (eventAnchor != null && projectAnchor != null) {
            throw new ServiceException("A deadline can anchor to an event or a parent project, not both.");
        }
        if (eventAnchor == null && projectAnchor == null) {
            return new Timing(null, null, null, deadline);
        }
        if (eventAnchor != null) {
            try {
                CalendarEvent event =
                        eventDAO
                                .findById(eventAnchor)
                                .orElseThrow(() -> new ServiceException("Anchor event was not found."));
                int offset = offsetDays == null ? 0 : offsetDays;
                if (offsetDays == null && deadline != null) {
                    offset = ProjectTimeline.offsetDays(event.getEventDate(), deadline);
                }
                return new Timing(eventAnchor, null, offset, null);
            } catch (SQLException e) {
                throw new ServiceException("Failed to look up anchor event", e);
            }
        }
        LocalDate parentDate =
                effectiveDeadlineOf(projectAnchor)
                        .orElseThrow(
                                () ->
                                        new ServiceException(
                                                "Parent project has no deadline to anchor to."));
        int offset = offsetDays == null ? 0 : offsetDays;
        if (offsetDays == null && deadline != null) {
            offset = ProjectTimeline.offsetDays(parentDate, deadline);
        }
        return new Timing(null, projectAnchor, offset, null);
    }

    private ProjectColor nextColor() {
        EnumSet<ProjectColor> used = EnumSet.noneOf(ProjectColor.class);
        for (Project root : listRoots()) {
            used.add(root.getColor().orElseGet(() -> ProjectColor.fallback(root.getId())));
        }
        for (ProjectColor color : ProjectColor.values()) {
            if (!used.contains(color)) {
                return color;
            }
        }
        ProjectColor[] values = ProjectColor.values();
        return values[listRoots().size() % values.length];
    }

    private Project requireProject(String id) {
        requireId(id);
        try {
            return projectDAO
                    .findById(id)
                    .orElseThrow(() -> new ServiceException("Project was not found."));
        } catch (SQLException e) {
            throw new ServiceException("Failed to load project", e);
        }
    }

    private static void requireId(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("Project is required");
        }
    }

    private static String requireTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new ServiceException("Title is required.");
        }
        return title.strip();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private record Timing(
            String anchorEventId, String anchorProjectId, Integer offsetDays, LocalDate deadline) {}
}
