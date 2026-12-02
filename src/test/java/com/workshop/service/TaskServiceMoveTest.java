package com.workshop.service;

import com.workshop.db.EventDAO;
import com.workshop.db.TaskDAO;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import com.workshop.MemoryDbExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(MemoryDbExtension.class)
class TaskServiceMoveTest {

    @Test
    void moveWithinHorizonSwapsOrder() throws SQLException {
        TaskDAO taskDAO = new TaskDAO();
        String a = UUID.randomUUID().toString();
        String b = UUID.randomUUID().toString();
        taskDAO.insert(
                new Task(
                        a,
                        "A",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        0,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDateTime.of(2026, 1, 1, 8, 0)));
        taskDAO.insert(
                new Task(
                        b,
                        "B",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        1,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        null,
                        null,
                        LocalDateTime.of(2026, 1, 1, 8, 0)));

        RecurrenceService rs = new RecurrenceService(taskDAO, new EventDAO());
        TaskService ts = new TaskService(taskDAO, rs);
        Task first = taskDAO.findById(a).orElseThrow();
        ts.moveWithinHorizon(Horizon.DAILY, first, 1);
        List<Task> row = taskDAO.findByHorizon(Horizon.DAILY);
        assertEquals(b, row.get(0).getId());
        assertEquals(a, row.get(1).getId());
    }
}
