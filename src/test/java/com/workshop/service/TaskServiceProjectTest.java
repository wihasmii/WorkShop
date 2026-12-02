package com.workshop.service;

import com.workshop.MemoryDbExtension;
import com.workshop.db.EventDAO;
import com.workshop.db.ProjectDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class TaskServiceProjectTest {

    private TaskDAO taskDAO;
    private TaskService tasks;
    private ProjectService projects;

    @BeforeEach
    void setUp() {
        taskDAO = new TaskDAO();
        EventDAO events = new EventDAO();
        tasks = new TaskService(taskDAO, new RecurrenceService(taskDAO, events));
        projects = new ProjectService(new ProjectDAO(), taskDAO, events);
    }

    @Test
    void projectTaskRejectsRecurringHorizonAndRoundTripsMembership() throws Exception {
        var project = projects.create("Launch", null, null, null, null);
        Task daily =
                openTask("Standup", Horizon.DAILY, project.getId());
        assertThrows(ServiceException.class, () -> tasks.insertTask(daily));

        Task backlog = openTask("Outline", Horizon.BACKLOG, project.getId());
        tasks.insertTask(backlog);
        Task loaded = taskDAO.findById(backlog.getId()).orElseThrow();
        assertEquals(project.getId(), loaded.getProjectId().orElseThrow());
        assertEquals(1, tasks.listTasksInProject(project.getId()).size());
        assertTrue(tasks.listMiscellaneousTasks().stream().noneMatch(t -> t.getId().equals(backlog.getId())));

        loaded.setProjectId(null);
        loaded.setHorizon(Horizon.DAILY);
        tasks.updateTask(loaded);
        assertTrue(tasks.listMiscellaneousTasks().stream().anyMatch(t -> t.getId().equals(loaded.getId())));
        assertTrue(tasks.listTasksInProject(project.getId()).isEmpty());
    }

    @Test
    void completedProjectTaskStaysOutOfRecentlyCompleted() {
        var project = projects.create("Launch", null, null, null, null);
        Task backlog = openTask("Outline", Horizon.BACKLOG, project.getId());
        tasks.insertTask(backlog);
        tasks.completeTask(backlog.getId(), LocalDate.of(2026, 10, 7));

        assertTrue(tasks.listRecentlyCompleted().isEmpty());
        assertEquals(TaskStatus.DONE, tasks.listTasksInProject(project.getId()).getFirst().getStatus());
    }

    private static Task openTask(String title, Horizon horizon, String projectId) {
        return new Task(
                java.util.UUID.randomUUID().toString(),
                title,
                TaskStatus.OPEN,
                horizon,
                Priority.MEDIUM,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                projectId,
                LocalDateTime.of(2026, 10, 7, 9, 0));
    }
}
