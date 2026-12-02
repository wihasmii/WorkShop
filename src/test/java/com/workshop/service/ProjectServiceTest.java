package com.workshop.service;

import com.workshop.MemoryDbExtension;
import com.workshop.db.EventDAO;
import com.workshop.db.ProjectDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Project;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.ProjectColor;
import com.workshop.model.enums.ProjectStatus;
import com.workshop.model.enums.TaskStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class ProjectServiceTest {

    private ProjectDAO projectDAO;
    private TaskDAO taskDAO;
    private EventDAO eventDAO;
    private ProjectService projects;

    @BeforeEach
    void setUp() {
        projectDAO = new ProjectDAO();
        taskDAO = new TaskDAO();
        eventDAO = new EventDAO();
        projects = new ProjectService(projectDAO, taskDAO, eventDAO);
    }

    @Test
    void rootColorIsSharedAndChildrenDoNotKeepTheirOwn() {
        Project root = projects.create("Root", null, null, null, null);
        ProjectColor color = root.getColor().orElseThrow();
        Project child = projects.create("Child", null, root.getId(), null, null);
        Project grand = projects.create("Grand", null, child.getId(), null, null);
        assertTrue(child.getColor().isEmpty());
        assertEquals(color, projects.rootColor(grand.getId()).orElseThrow());
        assertTrue(projects.rootColor(null).isEmpty());

        child.setColor(ProjectColor.PINK);
        projects.update(child);
        assertTrue(projects.findById(child.getId()).orElseThrow().getColor().isEmpty());

        Project second = projects.create("Second", null, null, null, null);
        assertNotEquals(color, second.getColor().orElseThrow());
    }

    @Test
    void rejectsNestingPastMaxDepth() {
        Project root = projects.create("Root", null, null, null, null);
        Project mid = projects.create("Mid", null, root.getId(), null, null);
        Project leaf = projects.create("Leaf", null, mid.getId(), null, null);
        ServiceException ex =
                assertThrows(
                        ServiceException.class,
                        () -> projects.create("Too deep", null, leaf.getId(), null, null));
        assertTrue(ex.getMessage().contains("3"));
    }

    @Test
    void rejectsMovingProjectUnderItsDescendant() {
        Project root = projects.create("Root", null, null, null, null);
        Project child = projects.create("Child", null, root.getId(), null, null);
        root.setParentProjectId(child.getId());
        assertThrows(ServiceException.class, () -> projects.update(root));
    }

    @Test
    void completeBlockedUntilChildAndTaskAreDone() throws SQLException {
        Project root = projects.create("Root", null, null, null, null);
        Project child = projects.create("Child", null, root.getId(), null, null);
        String taskId = insertOpenTask("Write spec");
        taskDAO.setProjectId(taskId, root.getId());

        assertTrue(projects.completionBlockReason(root.getId()).orElseThrow().contains("Child"));
        projects.complete(child.getId());
        assertTrue(projects.completionBlockReason(root.getId()).orElseThrow().contains("task"));

        Task task = taskDAO.findById(taskId).orElseThrow();
        task.setStatus(TaskStatus.DONE);
        taskDAO.update(task);
        projects.complete(root.getId());
        assertEquals(ProjectStatus.DONE, projects.findById(root.getId()).orElseThrow().getStatus());
    }

    @Test
    void progressCountsDirectChildrenAndAssignedTasks() throws SQLException {
        Project root = projects.create("Root", null, null, null, null);
        Project child = projects.create("Child", null, root.getId(), null, null);
        String taskId = insertOpenTask("Do it");
        taskDAO.setProjectId(taskId, root.getId());

        ProjectProgress open = projects.progress(root.getId());
        assertEquals(0, open.completed());
        assertEquals(2, open.total());

        projects.complete(child.getId());
        Task task = taskDAO.findById(taskId).orElseThrow();
        task.setStatus(TaskStatus.DONE);
        taskDAO.update(task);
        ProjectProgress done = projects.progress(root.getId());
        assertEquals(2, done.completed());
        assertEquals(2, done.total());
    }

    @Test
    void deleteBlockedWhenChildrenOrTasksRemain() throws SQLException {
        Project root = projects.create("Root", null, null, null, null);
        projects.create("Child", null, root.getId(), null, null);
        assertThrows(ServiceException.class, () -> projects.delete(root.getId()));

        Project solo = projects.create("Solo", null, null, null, null);
        taskDAO.setProjectId(insertOpenTask("Attached"), solo.getId());
        assertThrows(ServiceException.class, () -> projects.delete(solo.getId()));
    }

    @Test
    void backlogClearsAnchorAndTreeListsRoots() throws SQLException {
        eventDAO.insert(
                new CalendarEvent(
                        "evt",
                        "Review",
                        LocalDate.of(2026, 12, 1),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null));
        Project anchored = projects.create("Anchored", "note", null, "evt", -1);
        assertEquals("evt", anchored.getAnchorEventId().orElseThrow());
        assertEquals(-1, anchored.getAnchorOffsetDays().orElseThrow());

        anchored.setAnchorEventId(null);
        anchored.setAnchorOffsetDays(4);
        projects.update(anchored);
        Project reloaded = projects.findById(anchored.getId()).orElseThrow();
        assertTrue(reloaded.getAnchorEventId().isEmpty());
        assertTrue(reloaded.getAnchorOffsetDays().isEmpty());
        assertEquals(1, projects.getTree().size());
    }

    @Test
    void timelineUsesDirectChildrenAndDragKeepsTheAnchor() throws SQLException {
        eventDAO.insert(
                new CalendarEvent(
                        "evt",
                        "Review",
                        LocalDate.of(2026, 10, 1),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null));
        Project root = projects.create("Launch", null, null, "evt", 10);
        Project child = projects.create("Beta", null, root.getId(), "evt", 20);
        Project grandchild = projects.create("Polish", null, child.getId(), "evt", 5);
        projects.create("Someday", null, root.getId(), null, null);
        String rootTask = insertAnchoredTask("Root task", root.getId(), 2);
        insertAnchoredTask("Child task", child.getId(), 4);
        insertAnchoredTask("Grand task", grandchild.getId(), 3);

        LocalDate today = LocalDate.of(2026, 10, 1);
        ProjectTimeline rootLine = projects.timeline(root.getId(), today).orElseThrow();
        assertEquals(LocalDate.of(2026, 10, 11), rootLine.finalDeadline().date());
        assertEquals(LocalDate.of(2026, 10, 21), rootLine.rangeEnd());
        assertEquals(0.5, rootLine.fraction(rootLine.finalDeadline().date()), 0.001);
        assertEquals(2, rootLine.markers().size());
        assertTrue(
                rootLine.markers().stream()
                        .anyMatch(m -> m.id().equals(child.getId()) && m.kind() == TimelineMarker.Kind.CHILD_PROJECT));
        assertTrue(rootLine.markers().stream().noneMatch(m -> m.id().equals(grandchild.getId())));
        assertTrue(
                rootLine.markers().stream()
                        .noneMatch(m -> m.title().equals("Child task") || m.title().equals("Grand task")));
        TimelineMarker rootTaskMarker =
                rootLine.markers().stream()
                        .filter(m -> m.kind() == TimelineMarker.Kind.TASK)
                        .findFirst()
                        .orElseThrow();
        assertEquals(0.1, rootLine.fraction(rootTaskMarker.date()), 0.001);

        ProjectTimeline childLine = projects.timeline(child.getId(), today).orElseThrow();
        assertTrue(childLine.markers().stream().anyMatch(m -> m.id().equals(grandchild.getId())));
        assertTrue(childLine.markers().stream().anyMatch(m -> m.title().equals("Child task")));
        assertTrue(childLine.markers().stream().noneMatch(m -> m.title().equals("Root task")));

        projects.setEffectiveDeadline(root.getId(), LocalDate.of(2026, 10, 15));
        assertEquals(14, projects.findById(root.getId()).orElseThrow().getAnchorOffsetDays().orElseThrow());
        TaskService taskService = new TaskService(taskDAO, new RecurrenceService(taskDAO, eventDAO));
        taskService.setEffectiveDeadline(rootTask, LocalDate.of(2026, 10, 6));
        assertEquals(5, taskDAO.findById(rootTask).orElseThrow().getAnchorOffsetDays().orElseThrow());

        eventDAO.updateDate("evt", LocalDate.of(2026, 10, 2));
        assertEquals(
                LocalDate.of(2026, 10, 16),
                projects.timeline(root.getId(), today).orElseThrow().finalDeadline().date());
    }

    @Test
    void fixedDeadlineStandsWithoutAnEventAndDragWritesTheDate() throws SQLException {
        Project project = projects.create("Launch", null, null, null, null);
        project.setDeadline(LocalDate.of(2026, 12, 1));
        projects.update(project);

        ProjectTimeline timeline =
                projects.timeline(project.getId(), LocalDate.of(2026, 10, 1)).orElseThrow();
        assertEquals(LocalDate.of(2026, 12, 1), timeline.finalDeadline().date());
        assertTrue(timeline.finalDeadline().anchorEventId() == null);

        projects.setEffectiveDeadline(project.getId(), LocalDate.of(2026, 12, 20));
        Project moved = projects.findById(project.getId()).orElseThrow();
        assertEquals(LocalDate.of(2026, 12, 20), moved.getDeadline().orElseThrow());
        assertTrue(moved.getAnchorEventId().isEmpty());

        TaskService taskService = new TaskService(taskDAO, new RecurrenceService(taskDAO, eventDAO));
        Task task =
                new Task(
                        java.util.UUID.randomUUID().toString(),
                        "Draft",
                        TaskStatus.OPEN,
                        Horizon.EVENT_ANCHORED,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        project.getId(),
                        LocalDate.of(2026, 11, 1),
                        LocalDateTime.of(2026, 10, 7, 9, 0));
        taskService.insertTask(task);
        assertEquals(LocalDate.of(2026, 11, 1), taskDAO.findById(task.getId()).orElseThrow().getDeadline().orElseThrow());
        taskService.setEffectiveDeadline(task.getId(), LocalDate.of(2026, 11, 5));
        Task shifted = taskDAO.findById(task.getId()).orElseThrow();
        assertEquals(LocalDate.of(2026, 11, 5), shifted.getDeadline().orElseThrow());
        assertTrue(shifted.getAnchorEventId().isEmpty());
        assertTrue(taskService.listTasksInProject(project.getId()).stream().anyMatch(t -> t.getId().equals(task.getId())));
    }

    private String insertOpenTask(String title) throws SQLException {
        String id = java.util.UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        id,
                        title,
                        TaskStatus.OPEN,
                        Horizon.BACKLOG,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDateTime.of(2026, 10, 7, 9, 0)));
        return id;
    }

    private String insertAnchoredTask(String title, String projectId, int offsetDays) throws SQLException {
        String id = java.util.UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        id,
                        title,
                        TaskStatus.OPEN,
                        Horizon.EVENT_ANCHORED,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        "evt",
                        offsetDays,
                        null,
                        null,
                        null,
                        projectId,
                        LocalDateTime.of(2026, 10, 7, 9, 0)));
        return id;
    }
}
