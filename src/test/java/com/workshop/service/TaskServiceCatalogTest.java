package com.workshop.service;

import com.workshop.MemoryDbExtension;
import com.workshop.db.EventDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.CalendarEvent;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class TaskServiceCatalogTest {

    private TaskDAO taskDAO;
    private EventDAO eventDAO;
    private TaskService taskService;

    @BeforeEach
    void setUp() {
        taskDAO = new TaskDAO();
        eventDAO = new EventDAO();
        taskService = new TaskService(taskDAO, new RecurrenceService(taskDAO, eventDAO));
    }

    @Test
    void completedBacklogLeavesCatalogAndAppearsInRecentlyCompleted() throws SQLException {
        String backlogId = insertOpen("Errand", Horizon.BACKLOG, null, null);
        String dailyId = insertOpen("Standup", Horizon.DAILY, "FREQ=DAILY", null);

        taskService.completeTask(backlogId, LocalDate.of(2026, 5, 21));
        taskService.completeTask(dailyId, LocalDate.of(2026, 5, 21));

        List<String> catalogIds =
                taskService.listCatalogTasks().stream().map(Task::getId).toList();
        assertFalse(catalogIds.contains(backlogId));
        assertTrue(catalogIds.contains(dailyId));

        List<Task> recent = taskService.listRecentlyCompleted();
        assertEquals(1, recent.size());
        assertEquals(backlogId, recent.get(0).getId());
        assertEquals(TaskStatus.DONE, recent.get(0).getStatus());
    }

    @Test
    void completedEventAnchoredIsRecentlyCompletedNewestFirst() throws SQLException {
        String eventId = UUID.randomUUID().toString();
        eventDAO.insert(
                new CalendarEvent(
                        eventId,
                        "Dentist",
                        LocalDate.of(2026, 6, 1),
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0),
                        null));

        String older = insertOpen("Prep old", Horizon.EVENT_ANCHORED, null, eventId);
        String newer = insertOpen("Prep new", Horizon.EVENT_ANCHORED, null, eventId);

        taskService.completeTask(older, LocalDate.of(2026, 5, 10));
        taskService.completeTask(newer, LocalDate.of(2026, 5, 20));

        List<Task> recent = taskService.listRecentlyCompleted();
        assertEquals(2, recent.size());
        assertEquals(newer, recent.get(0).getId());
        assertEquals(older, recent.get(1).getId());
        assertTrue(taskService.listCatalogTasks().isEmpty());
    }

    @Test
    void recentlyCompletedRespectsLimit() throws SQLException {
        for (int i = 0; i < 5; i++) {
            String id = insertOpen("B" + i, Horizon.BACKLOG, null, null);
            taskService.completeTask(id, LocalDate.of(2026, 5, 1).plusDays(i));
        }
        assertEquals(3, taskService.listRecentlyCompleted(3).size());
        assertEquals(5, taskService.listRecentlyCompleted(50).size());
    }

    private String insertOpen(String title, Horizon horizon, String rrule, String anchorEventId)
            throws SQLException {
        String id = UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        id,
                        title,
                        TaskStatus.OPEN,
                        horizon,
                        Priority.MEDIUM,
                        0,
                        rrule,
                        null,
                        anchorEventId,
                        anchorEventId == null ? null : 0,
                        null,
                        null,
                        LocalDateTime.of(2026, 1, 1, 8, 0)));
        return id;
    }
}
