package com.workshop.db;

import com.workshop.MemoryDbExtension;
import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class TaskNotesTest {

    @Test
    void insertAndLoadNotesRoundTrip() throws SQLException {
        TaskDAO dao = new TaskDAO();
        String id = UUID.randomUUID().toString();
        dao.insert(
                new Task(
                        id,
                        "With notes",
                        TaskStatus.OPEN,
                        Horizon.BACKLOG,
                        Priority.LOW,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "Buy milk\nand bread",
                        LocalDateTime.of(2026, 1, 1, 8, 0)));

        Task loaded = dao.findById(id).orElseThrow();
        assertEquals("Buy milk\nand bread", loaded.getNotes().orElseThrow());
    }

    @Test
    void updateClearsNotesWhenNull() throws SQLException {
        TaskDAO dao = new TaskDAO();
        String id = UUID.randomUUID().toString();
        Task task =
                new Task(
                        id,
                        "T",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "temporary",
                        LocalDateTime.of(2026, 1, 1, 8, 0));
        dao.insert(task);
        task.setNotes(null);
        dao.update(task);
        assertTrue(dao.findById(id).orElseThrow().getNotes().isEmpty());
    }
}
