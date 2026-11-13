package com.nexus.service;

import com.nexus.MemoryDbExtension;
import com.nexus.db.EventDAO;
import com.nexus.db.TaskDAO;
import com.nexus.model.Task;
import com.nexus.model.enums.Horizon;
import com.nexus.model.enums.Priority;
import com.nexus.model.enums.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class TaskServiceHorizonNormalizeTest {

    private TaskService taskService;

    @BeforeEach
    void setUp() {
        TaskDAO taskDAO = new TaskDAO();
        taskService = new TaskService(taskDAO, new RecurrenceService(taskDAO, new EventDAO()));
    }

    @Test
    void weeklySchedulePersistsCanonicalRrule() throws SQLException {
        Task t =
                base(
                        Horizon.WEEKLY_SCHEDULE,
                        WeeklyScheduleRrule.format(EnumSet.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)));
        taskService.insertTask(t);
        Task loaded = new TaskDAO().findById(t.getId()).orElseThrow();
        assertEquals("FREQ=WEEKLY;BYDAY=TU,TH", loaded.getRrule().orElseThrow());
    }

    @Test
    void dailyClearsRruleOnInsert() throws SQLException {
        Task t = base(Horizon.DAILY, "FREQ=DAILY");
        taskService.insertTask(t);
        assertTrue(new TaskDAO().findById(t.getId()).orElseThrow().getRrule().isEmpty());
    }

    @Test
    void weeklyScheduleRequiresWeekday() {
        Task t = base(Horizon.WEEKLY_SCHEDULE, null);
        assertThrows(ServiceException.class, () -> taskService.insertTask(t));
    }

    private static Task base(Horizon horizon, String rrule) {
        return new Task(
                UUID.randomUUID().toString(),
                "t",
                TaskStatus.OPEN,
                horizon,
                Priority.MEDIUM,
                null,
                rrule,
                null,
                null,
                null,
                null,
                null,
                LocalDateTime.of(2026, 1, 1, 8, 0));
    }
}
