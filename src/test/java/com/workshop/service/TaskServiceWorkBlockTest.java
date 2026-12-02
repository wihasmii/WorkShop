package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.workshop.MemoryDbExtension;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class TaskServiceWorkBlockTest {

    @Test
    void assignedTaskExcludedFromDueListOnSameDate() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String tid = UUID.randomUUID().toString();
        LocalDate day = LocalDate.of(2026, 6, 10);
        taskDAO.insert(
                new Task(
                        tid,
                        "In block",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        null,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        "slot-1",
                        day,
                        LocalDateTime.of(2026, 1, 1, 8, 0)));

        TaskService ts = new TaskService(taskDAO, new RecurrenceService(taskDAO, new EventDAO()));
        assertTrue(ts.getTasksForDate(day).stream().anyMatch(t -> t.getId().equals(tid)));
        assertTrue(ts.getDueTasksForDate(day).stream().noneMatch(t -> t.getId().equals(tid)));
    }

    @Test
    void futureAssignmentHiddenFromDueAndVisibleInAssignedBeforeBlockDay() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String tid = UUID.randomUUID().toString();
        LocalDate blockDay = LocalDate.now().plusDays(5);
        LocalDate viewDay = LocalDate.now().plusDays(2);
        taskDAO.insert(
                new Task(
                        tid,
                        "Later block",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        null,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        "slot-1",
                        blockDay,
                        LocalDateTime.of(2026, 1, 1, 8, 0)));

        TaskService ts = new TaskService(taskDAO, new RecurrenceService(taskDAO, new EventDAO()));
        assertTrue(ts.getTasksForDate(viewDay).stream().anyMatch(t -> t.getId().equals(tid)));
        assertTrue(ts.getDueTasksForDate(viewDay).stream().noneMatch(t -> t.getId().equals(tid)));
        assertEquals(1, taskDAO.findAssignedToDate(viewDay).size());
    }

    @Test
    void assignDateMustBeWithinTwoWeekWindow() {
        LocalDate tooFar = LocalDate.now().plusDays(TaskService.WORK_BLOCK_ASSIGN_WINDOW_DAYS + 1);
        ServiceException ex =
                assertThrows(
                        ServiceException.class,
                        () -> TaskService.validateWorkBlockAssignDate(tooFar));
        assertTrue(ex.getMessage().contains("next two weeks"));
    }
}
