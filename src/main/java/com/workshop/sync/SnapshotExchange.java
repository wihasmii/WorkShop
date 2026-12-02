package com.workshop.sync;

import com.workshop.db.DatabaseManager;
import com.workshop.db.SchemaMigrator;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Reads/writes logical snapshots through JDBC (services stay free of SQL). */
public final class SnapshotExchange {

    public SnapshotPayload exportAll() throws SyncException {
        try {
            Connection conn = DatabaseManager.getConnection();
            return new SnapshotPayload(
                    SnapshotPayload.PAYLOAD_FORMAT,
                    SchemaMigrator.readUserVersion(conn),
                    UUID.randomUUID().toString(),
                    Instant.now(),
                    readTable(conn, "recurring_slots"),
                    readTable(conn, "calendar_events"),
                    readTable(conn, "projects"),
                    readTable(conn, "tasks"));
        } catch (SQLException e) {
            throw new SyncException("Failed to export local data", e);
        }
    }

    public void importAll(SnapshotPayload payload) throws SyncException {
        if (payload.formatVersion() != SnapshotPayload.PAYLOAD_FORMAT) {
            throw new SyncException("Unsupported payload format: " + payload.formatVersion());
        }
        try {
            Connection conn = DatabaseManager.getConnection();
            boolean previous = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM tasks");
                st.executeUpdate("DELETE FROM projects");
                st.executeUpdate("DELETE FROM calendar_events");
                st.executeUpdate("DELETE FROM recurring_slots");
                insertRows(conn, "recurring_slots", payload.slots());
                insertRows(conn, "calendar_events", payload.events());
                insertRows(conn, "projects", orderProjectsParentsFirst(payload.projects()));
                insertRows(conn, "tasks", payload.tasks());
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(previous);
            }
        } catch (SQLException e) {
            throw new SyncException("Failed to import snapshot", e);
        }
    }

    public boolean hasLocalData() throws SyncException {
        try {
            Connection conn = DatabaseManager.getConnection();
            try (Statement st = conn.createStatement()) {
                return count(st, "tasks")
                                + count(st, "projects")
                                + count(st, "calendar_events")
                                + count(st, "recurring_slots")
                        > 0;
            }
        } catch (SQLException e) {
            throw new SyncException("Failed to inspect local data", e);
        }
    }

    private static long count(Statement st, String table) throws SQLException {
        try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static List<Map<String, String>> readTable(Connection conn, String table)
            throws SQLException {
        List<Map<String, String>> rows = new ArrayList<>();
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {
            ResultSetMetaData meta = rs.getMetaData();
            int cols = meta.getColumnCount();
            while (rs.next()) {
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 1; i <= cols; i++) {
                    row.put(meta.getColumnName(i), rs.getString(i));
                }
                rows.add(row);
            }
        }
        return rows;
    }

    private static void insertRows(Connection conn, String table, List<Map<String, String>> rows)
            throws SQLException {
        if (rows.isEmpty()) {
            return;
        }
        for (Map<String, String> row : rows) {
            List<String> columns = new ArrayList<>(row.keySet());
            StringBuilder sql = new StringBuilder("INSERT INTO ").append(table).append(" (");
            StringBuilder placeholders = new StringBuilder();
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) {
                    sql.append(',');
                    placeholders.append(',');
                }
                sql.append(columns.get(i));
                placeholders.append('?');
            }
            sql.append(") VALUES (").append(placeholders).append(')');
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < columns.size(); i++) {
                    ps.setString(i + 1, row.get(columns.get(i)));
                }
                ps.executeUpdate();
            }
        }
    }

    /** Ensures parent projects are inserted before children (depth ≤ 3). */
    static List<Map<String, String>> orderProjectsParentsFirst(List<Map<String, String>> projects) {
        List<Map<String, String>> remaining = new ArrayList<>(projects);
        List<Map<String, String>> ordered = new ArrayList<>();
        java.util.Set<String> placed = new java.util.HashSet<>();
        while (!remaining.isEmpty()) {
            boolean progress = false;
            for (var it = remaining.iterator(); it.hasNext(); ) {
                Map<String, String> row = it.next();
                String parent = row.get("parent_project_id");
                if (parent == null || parent.isBlank() || placed.contains(parent)) {
                    ordered.add(row);
                    placed.add(row.get("id"));
                    it.remove();
                    progress = true;
                }
            }
            if (!progress) {
                ordered.addAll(remaining);
                break;
            }
        }
        return ordered;
    }
}
