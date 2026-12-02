package com.workshop.db;

import com.workshop.MemoryDbExtension;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class SchemaMigratorTest {

    @Test
    void initializeSchemaSetsLatestUserVersion() throws SQLException {
        assertEquals(
                SchemaMigrator.VERSION_ANCHOR_PROJECT,
                SchemaMigrator.readUserVersion(DatabaseManager.getConnection()));
    }

    @Test
    void migrateSplitsWeeklyByByday() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        // Simulate a pre-v2 DB that still has WEEKLY rows.
        SchemaMigrator.setUserVersion(conn, 1);
        insertLegacyWeekly("with-byday", "FREQ=WEEKLY;BYDAY=MO,WE");
        insertLegacyWeekly("no-byday", "FREQ=WEEKLY");
        insertLegacyWeekly("null-rrule", null);

        SchemaMigrator.migrateIfNeeded(conn);

        TaskDAO dao = new TaskDAO();
        assertEquals(Horizon.WEEKLY_SCHEDULE, dao.findById("with-byday").orElseThrow().getHorizon());
        assertEquals(Horizon.WEEKLY_BACKLOG, dao.findById("no-byday").orElseThrow().getHorizon());
        assertEquals(Horizon.WEEKLY_BACKLOG, dao.findById("null-rrule").orElseThrow().getHorizon());
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void migrateClearsRruleOnNonWeeklySchedule() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        SchemaMigrator.setUserVersion(conn, 2);
        TaskDAO dao = new TaskDAO();
        dao.insert(
                new com.workshop.model.Task(
                        "daily-rrule",
                        "Standup",
                        TaskStatus.OPEN,
                        Horizon.DAILY,
                        Priority.MEDIUM,
                        null,
                        "FREQ=DAILY",
                        null,
                        null,
                        null,
                        null,
                        null,
                        java.time.LocalDateTime.of(2026, 1, 1, 8, 0)));
        SchemaMigrator.migrateIfNeeded(conn);
        assertEquals(Optional.empty(), dao.findById("daily-rrule").orElseThrow().getRrule());
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void migrateIsIdempotent() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        SchemaMigrator.setUserVersion(conn, 1);
        insertLegacyWeekly("once", "FREQ=WEEKLY;BYDAY=TU");
        SchemaMigrator.migrateIfNeeded(conn);
        SchemaMigrator.migrateIfNeeded(conn);
        assertEquals(Horizon.WEEKLY_SCHEDULE, new TaskDAO().findById("once").orElseThrow().getHorizon());
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void migrateAddsNotesColumn() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        assertTrue(SchemaMigrator.columnExists(conn, "tasks", "notes"));
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void migrateProjectsIsIdempotentFromVersion4() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        SchemaMigrator.setUserVersion(conn, SchemaMigrator.VERSION_TASK_NOTES);
        SchemaMigrator.migrateIfNeeded(conn);
        assertTrue(SchemaMigrator.columnExists(conn, "tasks", "project_id"));
        assertTrue(SchemaMigrator.columnExists(conn, "projects", "anchor_event_id"));
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
        SchemaMigrator.migrateIfNeeded(conn);
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void initializeSchemaUpgradesTasksTableThatPredatesProjectId() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("DROP TABLE tasks");
            st.executeUpdate(
                    """
                    CREATE TABLE tasks (
                        id                  TEXT PRIMARY KEY,
                        title               TEXT NOT NULL,
                        status              TEXT NOT NULL DEFAULT 'OPEN',
                        horizon             TEXT NOT NULL,
                        priority            TEXT NOT NULL DEFAULT 'MEDIUM',
                        priority_order      INTEGER,
                        rrule               TEXT,
                        last_completed      TEXT,
                        anchor_event_id     TEXT,
                        anchor_offset_days  INTEGER,
                        assigned_slot_id    TEXT,
                        assigned_date       TEXT,
                        notes               TEXT,
                        created_at          TEXT NOT NULL
                    )""");
            st.executeUpdate("PRAGMA user_version = " + SchemaMigrator.VERSION_TASK_NOTES);
        }

        DatabaseManager.initializeSchema();

        assertTrue(SchemaMigrator.columnExists(conn, "tasks", "project_id"));
        assertTrue(SchemaMigrator.columnExists(conn, "tasks", "deadline"));
        assertTrue(SchemaMigrator.columnExists(conn, "projects", "deadline"));
        assertTrue(SchemaMigrator.columnExists(conn, "projects", "color"));
        assertTrue(tableExists(conn, "sync_state"));
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void migrateAddsColorColumnWhenVersionIsFixedDeadline() throws SQLException {
        Connection conn = DatabaseManager.getConnection();
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("ALTER TABLE projects DROP COLUMN color");
            st.executeUpdate("PRAGMA user_version = " + SchemaMigrator.VERSION_FIXED_DEADLINE);
        }

        SchemaMigrator.migrateIfNeeded(conn);

        assertTrue(SchemaMigrator.columnExists(conn, "projects", "color"));
        assertEquals(SchemaMigrator.VERSION_ANCHOR_PROJECT, SchemaMigrator.readUserVersion(conn));
    }

    @Test
    void fromDbRejectsUnmigratedWeekly() {
        assertThrows(IllegalArgumentException.class, () -> Horizon.fromDb("WEEKLY"));
    }

    private static boolean tableExists(Connection conn, String table) throws SQLException {
        try (var st = conn.createStatement();
                var rs =
                        st.executeQuery(
                                "SELECT name FROM sqlite_master WHERE type='table' AND name='"
                                        + table
                                        + "'")) {
            return rs.next();
        }
    }

    private static void insertLegacyWeekly(String id, String rrule) throws SQLException {
        String sql =
                """
                INSERT INTO tasks (id, title, status, horizon, priority, priority_order, rrule, last_completed,
                    anchor_event_id, anchor_offset_days, assigned_slot_id, assigned_date, created_at)
                VALUES (?, ?, ?, 'WEEKLY', ?, NULL, ?, NULL, NULL, NULL, NULL, NULL, ?)""";
        try (PreparedStatement ps = DatabaseManager.getConnection().prepareStatement(sql)) {
            ps.setString(1, id);
            ps.setString(2, "legacy");
            ps.setString(3, TaskStatus.OPEN.toDb());
            ps.setString(4, Priority.MEDIUM.toDb());
            ps.setString(5, rrule);
            ps.setString(6, "2026-01-01T08:00:00");
            ps.executeUpdate();
        }
    }
}
