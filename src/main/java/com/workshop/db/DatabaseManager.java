package com.workshop.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Owns the JDBC {@link Connection} and applies schema DDL on startup.
 *
 * <p>Tests should set system property {@code workshop.db.url} (e.g. {@code jdbc:sqlite::memory:}) before the
 * first call to {@link #getConnection()}.</p>
 */
public final class DatabaseManager {

    public static final String DB_URL_PROPERTY = "workshop.db.url";
    /** Deprecated alias kept so existing launch scripts keep working. */
    public static final String LEGACY_DB_URL_PROPERTY = "nexus.db.url";

    private static Connection connection;

    private DatabaseManager() {}

    public static synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            String url = System.getProperty(DB_URL_PROPERTY);
            if (url == null || url.isBlank()) {
                url = System.getProperty(LEGACY_DB_URL_PROPERTY);
            }
            if (url == null || url.isBlank()) {
                url = defaultFileUrl();
            }
            connection = DriverManager.getConnection(url);
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
            }
        }
        return connection;
    }

    /**
     * Creates tables and indexes if they do not exist (idempotent).
     */
    public static void initializeSchema() throws SQLException {
        Connection conn = getConnection();
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS slot_groups (
                        id     TEXT PRIMARY KEY,
                        name   TEXT NOT NULL,
                        color  TEXT NOT NULL
                    )""");
            st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS recurring_slots (
                        id            TEXT PRIMARY KEY,
                        title         TEXT NOT NULL,
                        day_of_week   INTEGER NOT NULL,
                        start_time    TEXT NOT NULL,
                        end_time      TEXT NOT NULL,
                        is_work_block INTEGER NOT NULL DEFAULT 0,
                        group_id      TEXT REFERENCES slot_groups(id) ON DELETE SET NULL
                    )""");
            st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS calendar_events (
                        id          TEXT PRIMARY KEY,
                        title       TEXT NOT NULL,
                        event_date  TEXT NOT NULL,
                        start_time  TEXT NOT NULL,
                        end_time    TEXT NOT NULL,
                        notes       TEXT
                    )""");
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
                        anchor_project_id   TEXT REFERENCES projects(id) ON DELETE SET NULL,
                        created_at          TEXT NOT NULL
                    )""");
            st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS tasks (
                        id                  TEXT PRIMARY KEY,
                        title               TEXT NOT NULL,
                        status              TEXT NOT NULL DEFAULT 'OPEN',
                        horizon             TEXT NOT NULL,
                        priority            TEXT NOT NULL DEFAULT 'MEDIUM',
                        priority_order      INTEGER,
                        rrule               TEXT,
                        last_completed      TEXT,
                        anchor_event_id     TEXT REFERENCES calendar_events(id) ON DELETE SET NULL,
                        anchor_offset_days  INTEGER,
                        deadline            TEXT,
                        assigned_slot_id    TEXT,
                        assigned_date       TEXT,
                        notes               TEXT,
                        project_id          TEXT REFERENCES projects(id) ON DELETE SET NULL,
                        anchor_project_id   TEXT REFERENCES projects(id) ON DELETE SET NULL,
                        created_at          TEXT NOT NULL
                    )""");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tasks_horizon ON tasks(horizon)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tasks_anchor ON tasks(anchor_event_id)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tasks_assigned ON tasks(assigned_date)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_events_date ON calendar_events(event_date)");
            st.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_projects_parent ON projects(parent_project_id)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_projects_status ON projects(status)");
            st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS sync_state (
                        id                 INTEGER PRIMARY KEY CHECK (id = 1),
                        provider_id        TEXT NOT NULL,
                        folder_path        TEXT,
                        last_snapshot_id   TEXT,
                        last_push_at       TEXT,
                        last_pull_at       TEXT,
                        local_revision     INTEGER NOT NULL DEFAULT 0
                    )""");
        }
        // Migrations after base DDL. Indexes on columns added by migration (tasks.project_id)
        // are created inside SchemaMigrator, after ALTER TABLE, so an existing database can start.
        SchemaMigrator.migrateIfNeeded(conn);
    }

    /**
     * Closes the shared connection (for tests or shutdown).
     */
    public static synchronized void resetConnectionForTests() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
        connection = null;
    }

    private static String defaultFileUrl() {
        try {
            Path dir = Path.of(System.getProperty("user.home"), ".workshop");
            Files.createDirectories(dir);
            Path db = dir.resolve("workshop.db");
            migrateLegacyDatabaseIfNeeded(db);
            return "jdbc:sqlite:" + db.toAbsolutePath();
        } catch (Exception e) {
            throw new IllegalStateException("Could not prepare default database path", e);
        }
    }

    /** Copies {@code ~/.nexus/nexus.db} into {@code ~/.workshop/workshop.db} once if needed. */
    private static void migrateLegacyDatabaseIfNeeded(Path workshopDb) throws Exception {
        if (Files.exists(workshopDb)) {
            return;
        }
        Path legacy = Path.of(System.getProperty("user.home"), ".nexus", "nexus.db");
        if (!Files.isRegularFile(legacy)) {
            return;
        }
        Files.copy(legacy, workshopDb);
        for (String suffix : List.of("-wal", "-shm", "-journal")) {
            Path side = Path.of(legacy.toString() + suffix);
            if (Files.isRegularFile(side)) {
                Files.copy(side, Path.of(workshopDb.toString() + suffix));
            }
        }
    }
}
