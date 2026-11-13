package com.nexus.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Applies ordered schema migrations after base {@code CREATE IF NOT EXISTS} DDL.
 *
 * <p>Uses SQLite {@code PRAGMA user_version}.
 *
 * <ul>
 *   <li>{@code 2} — split legacy {@code WEEKLY} → {@code WEEKLY_BACKLOG} / {@code WEEKLY_SCHEDULE}
 *   <li>{@code 3} — clear user RRULE on non–weekly-schedule rows (RRULE internalized)
 *   <li>{@code 4} — {@code tasks.notes} column (task descriptions)
 *   <li>{@code 5} — {@code projects} table and {@code tasks.project_id}
 *   <li>{@code 6} — optional fixed {@code deadline} on tasks and projects
 *   <li>{@code 7} — {@code projects.color} for the root project bar
 * </ul>
 */
public final class SchemaMigrator {

    public static final int VERSION_HORIZON_V2 = 2;
    public static final int VERSION_RRULE_INTERNALIZED = 3;
    public static final int VERSION_TASK_NOTES = 4;
    public static final int VERSION_PROJECTS = 5;
    public static final int VERSION_FIXED_DEADLINE = 6;
    public static final int VERSION_PROJECT_COLOR = 7;

    private SchemaMigrator() {}

    public static void migrateIfNeeded(Connection conn) throws SQLException {
        int version = readUserVersion(conn);
        if (version < VERSION_HORIZON_V2) {
            migrateToHorizonV2(conn);
            setUserVersion(conn, VERSION_HORIZON_V2);
            version = VERSION_HORIZON_V2;
        }
        if (version < VERSION_RRULE_INTERNALIZED) {
            migrateRruleInternalized(conn);
            setUserVersion(conn, VERSION_RRULE_INTERNALIZED);
            version = VERSION_RRULE_INTERNALIZED;
        }
        if (version < VERSION_TASK_NOTES) {
            migrateTaskNotes(conn);
            setUserVersion(conn, VERSION_TASK_NOTES);
            version = VERSION_TASK_NOTES;
        }
        if (version < VERSION_PROJECTS) {
            migrateProjects(conn);
            setUserVersion(conn, VERSION_PROJECTS);
            version = VERSION_PROJECTS;
        }
        if (version < VERSION_FIXED_DEADLINE) {
            migrateFixedDeadline(conn);
            setUserVersion(conn, VERSION_FIXED_DEADLINE);
            version = VERSION_FIXED_DEADLINE;
        }
        if (version < VERSION_PROJECT_COLOR) {
            migrateProjectColor(conn);
            setUserVersion(conn, VERSION_PROJECT_COLOR);
        }
    }

    /**
     * Splits legacy {@code horizon = 'WEEKLY'}:
     *
     * <ul>
     *   <li>RRULE contains {@code BYDAY=} → {@code WEEKLY_SCHEDULE}
     *   <li>otherwise → {@code WEEKLY_BACKLOG}
     * </ul>
     */
    static void migrateToHorizonV2(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(
                    """
                    UPDATE tasks
                    SET horizon = 'WEEKLY_SCHEDULE'
                    WHERE horizon = 'WEEKLY'
                      AND rrule IS NOT NULL
                      AND upper(rrule) LIKE '%BYDAY=%'""");
            st.executeUpdate(
                    """
                    UPDATE tasks
                    SET horizon = 'WEEKLY_BACKLOG'
                    WHERE horizon = 'WEEKLY'""");
        }
    }

    /** Drop free-text RRULE from horizons that no longer use it; keep BYDAY storage for weekly schedule. */
    static void migrateRruleInternalized(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(
                    """
                    UPDATE tasks
                    SET rrule = NULL
                    WHERE horizon NOT IN ('WEEKLY_SCHEDULE')""");
        }
    }

    /** Optional notes/description on tasks (same idea as {@code calendar_events.notes}). */
    static void migrateTaskNotes(Connection conn) throws SQLException {
        if (columnExists(conn, "tasks", "notes")) {
            return;
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("ALTER TABLE tasks ADD COLUMN notes TEXT");
        }
    }

    /** Projects container plus optional task membership. */
    static void migrateProjects(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS projects (
                        id                  TEXT PRIMARY KEY,
                        title               TEXT NOT NULL,
                        notes               TEXT,
                        parent_project_id   TEXT REFERENCES projects(id) ON DELETE RESTRICT,
                        anchor_event_id     TEXT REFERENCES calendar_events(id) ON DELETE SET NULL,
                        anchor_offset_days  INTEGER,
                        deadline            TEXT,
                        status              TEXT NOT NULL DEFAULT 'OPEN',
                        sort_order          INTEGER,
                        color               TEXT,
                        created_at          TEXT NOT NULL
                    )""");
            st.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_projects_parent ON projects(parent_project_id)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_projects_status ON projects(status)");
        }
        if (!columnExists(conn, "tasks", "project_id")) {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate(
                        """
                        ALTER TABLE tasks ADD COLUMN project_id TEXT
                            REFERENCES projects(id) ON DELETE SET NULL""");
            }
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tasks_project ON tasks(project_id)");
        }
    }

    /** Stored calendar deadline, used when a task or project is not linked to an anchor event. */
    static void migrateFixedDeadline(Connection conn) throws SQLException {
        if (!columnExists(conn, "tasks", "deadline")) {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("ALTER TABLE tasks ADD COLUMN deadline TEXT");
            }
        }
        if (!columnExists(conn, "projects", "deadline")) {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("ALTER TABLE projects ADD COLUMN deadline TEXT");
            }
        }
    }

    static void migrateProjectColor(Connection conn) throws SQLException {
        if (columnExists(conn, "projects", "color")) {
            return;
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("ALTER TABLE projects ADD COLUMN color TEXT");
        }
    }

    static boolean columnExists(Connection conn, String table, String column) throws SQLException {
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    static int readUserVersion(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("PRAGMA user_version")) {
            if (rs.next()) {
                return rs.getInt(1);
            }
            return 0;
        }
    }

    static void setUserVersion(Connection conn, int version) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("PRAGMA user_version = " + version);
        }
    }
}
