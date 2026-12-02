package com.workshop.db;

import com.workshop.model.Task;
import com.workshop.model.enums.Horizon;
import com.workshop.model.enums.Priority;
import com.workshop.model.enums.TaskStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class TaskDAO {

    public void insert(Task task) throws SQLException {
        String sql =
                """
                INSERT INTO tasks (id, title, status, horizon, priority, priority_order, rrule, last_completed,
                    anchor_event_id, anchor_offset_days, deadline, assigned_slot_id, assigned_date, notes, project_id,
                    anchor_project_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bindTask(ps, task, true);
            ps.executeUpdate();
        }
    }

    public Optional<Task> findById(String id) throws SQLException {
        String sql = "SELECT * FROM tasks WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<Task> findByHorizon(Horizon horizon) throws SQLException {
        String sql =
                """
                SELECT * FROM tasks WHERE horizon = ?
                ORDER BY CASE priority WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END, priority_order NULLS LAST, title""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, horizon.toDb());
            try (ResultSet rs = ps.executeQuery()) {
                List<Task> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        }
    }

    public List<Task> findEventAnchored() throws SQLException {
        String sql = "SELECT * FROM tasks WHERE horizon = 'EVENT_ANCHORED'";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement st = c.prepareStatement(sql);
                ResultSet rs = st.executeQuery()) {
            List<Task> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        }
    }

    public List<Task> findAll() throws SQLException {
        String sql = "SELECT * FROM tasks ORDER BY horizon, title";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement st = c.prepareStatement(sql);
                ResultSet rs = st.executeQuery()) {
            return readTaskList(rs);
        }
    }

    /**
     * Completed one-shot tasks ({@code BACKLOG}, {@code EVENT_ANCHORED}), newest {@code last_completed}
     * first. Cap with {@code limit}.
     */
    public List<Task> findRecentlyCompletedOneShots(int limit) throws SQLException {
        if (limit < 1) {
            return List.of();
        }
        String sql =
                """
                SELECT * FROM tasks
                WHERE status = 'DONE'
                  AND horizon IN ('BACKLOG', 'EVENT_ANCHORED')
                  AND project_id IS NULL
                ORDER BY last_completed DESC NULLS LAST, created_at DESC
                LIMIT ?""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                return readTaskList(rs);
            }
        }
    }

    public List<Task> findByRrule(String rrule) throws SQLException {
        String sql = "SELECT * FROM tasks WHERE rrule = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, rrule);
            try (ResultSet rs = ps.executeQuery()) {
                return readTaskList(rs);
            }
        }
    }

    /**
     * Open assignments visible when planning on {@code viewDate}: work block reserved on {@code viewDate} or
     * any later date (leading up to the block day).
     */
    public List<Task> findAssignedToDate(LocalDate viewDate) throws SQLException {
        String sql =
                "SELECT * FROM tasks WHERE assigned_slot_id IS NOT NULL AND assigned_date >= ?"
                        + " AND status = 'OPEN' ORDER BY assigned_date, title";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, SqlDates.formatDate(viewDate));
            try (ResultSet rs = ps.executeQuery()) {
                return readTaskList(rs);
            }
        }
    }

    public void updateStatus(String id, TaskStatus status) throws SQLException {
        String sql = "UPDATE tasks SET status = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status.toDb());
            ps.setString(2, id);
            ps.executeUpdate();
        }
    }

    public void setLastCompleted(String id, LocalDate lastCompleted) throws SQLException {
        String sql = "UPDATE tasks SET last_completed = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            if (lastCompleted == null) {
                ps.setNull(1, Types.VARCHAR);
            } else {
                ps.setString(1, SqlDates.formatDate(lastCompleted));
            }
            ps.setString(2, id);
            ps.executeUpdate();
        }
    }

    public void updateWorkBlockAssignment(String taskId, String slotId, LocalDate assignedDate) throws SQLException {
        String sql = "UPDATE tasks SET assigned_slot_id = ?, assigned_date = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, slotId);
            ps.setString(2, SqlDates.formatDate(assignedDate));
            ps.setString(3, taskId);
            ps.executeUpdate();
        }
    }

    public void clearWorkBlockAssignment(String taskId) throws SQLException {
        String sql = "UPDATE tasks SET assigned_slot_id = NULL, assigned_date = NULL WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, taskId);
            ps.executeUpdate();
        }
    }

    public void updatePriorityOrder(String id, int priorityOrder) throws SQLException {
        String sql = "UPDATE tasks SET priority_order = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, priorityOrder);
            ps.setString(2, id);
            ps.executeUpdate();
        }
    }

    /** Membership used by project completion. Full task-form wiring is a later slice. */
    public void setProjectId(String taskId, String projectId) throws SQLException {
        String sql = "UPDATE tasks SET project_id = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, projectId);
            ps.setString(2, taskId);
            ps.executeUpdate();
        }
    }

    public int countTasksInProject(String projectId) throws SQLException {
        return countTasksInProject(projectId, null);
    }

    public int countOpenTasksInProject(String projectId) throws SQLException {
        return countTasksInProject(projectId, TaskStatus.OPEN);
    }

    private int countTasksInProject(String projectId, TaskStatus status) throws SQLException {
        String sql =
                status == null
                        ? "SELECT COUNT(*) FROM tasks WHERE project_id = ?"
                        : "SELECT COUNT(*) FROM tasks WHERE project_id = ? AND status = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, projectId);
            if (status != null) {
                ps.setString(2, status.toDb());
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public void update(Task task) throws SQLException {
        String sql =
                """
                UPDATE tasks SET title = ?, status = ?, horizon = ?, priority = ?, priority_order = ?, rrule = ?,
                    last_completed = ?, anchor_event_id = ?, anchor_offset_days = ?, deadline = ?, assigned_slot_id = ?,
                    assigned_date = ?, notes = ?, project_id = ?, anchor_project_id = ?, created_at = ?
                WHERE id = ?""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bindTask(ps, task, false);
            ps.executeUpdate();
        }
    }

    public void delete(String id) throws SQLException {
        String sql = "DELETE FROM tasks WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    private static void bindTask(PreparedStatement ps, Task t, boolean includeId) throws SQLException {
        int i = 1;
        if (includeId) {
            ps.setString(i++, t.getId());
        }
        ps.setString(i++, t.getTitle());
        ps.setString(i++, t.getStatus().toDb());
        ps.setString(i++, t.getHorizon().toDb());
        ps.setString(i++, t.getPriority().toDb());
        if (t.getPriorityOrder().isPresent()) {
            ps.setInt(i++, t.getPriorityOrder().get());
        } else {
            ps.setNull(i++, Types.INTEGER);
        }
        ps.setString(i++, t.getRrule().orElse(null));
        ps.setString(i++, t.getLastCompleted().map(LocalDate::toString).orElse(null));
        ps.setString(i++, t.getAnchorEventId().orElse(null));
        if (t.getAnchorOffsetDays().isPresent()) {
            ps.setInt(i++, t.getAnchorOffsetDays().get());
        } else {
            ps.setNull(i++, Types.INTEGER);
        }
        ps.setString(i++, t.getDeadline().map(LocalDate::toString).orElse(null));
        ps.setString(i++, t.getAssignedSlotId().orElse(null));
        ps.setString(i++, t.getAssignedDate().map(LocalDate::toString).orElse(null));
        ps.setString(i++, t.getNotes().orElse(null));
        ps.setString(i++, t.getProjectId().orElse(null));
        ps.setString(i++, t.getAnchorProjectId().orElse(null));
        ps.setString(i++, SqlDates.formatDateTime(t.getCreatedAt()));
        if (!includeId) {
            ps.setString(i, t.getId());
        }
    }

    private static List<Task> readTaskList(ResultSet rs) throws SQLException {
        List<Task> list = new ArrayList<>();
        while (rs.next()) {
            list.add(mapRow(rs));
        }
        return list;
    }

    private static Task mapRow(ResultSet rs) throws SQLException {
        Integer priorityOrder = (Integer) rs.getObject("priority_order");
        Integer anchorOffset = (Integer) rs.getObject("anchor_offset_days");
        String lastComp = rs.getString("last_completed");
        String assignedDateStr = rs.getString("assigned_date");
        String deadlineStr = rs.getString("deadline");
        return new Task(
                rs.getString("id"),
                rs.getString("title"),
                TaskStatus.fromDb(rs.getString("status")),
                Horizon.fromDb(rs.getString("horizon")),
                Priority.fromDb(rs.getString("priority")),
                priorityOrder,
                rs.getString("rrule"),
                lastComp == null ? null : LocalDate.parse(lastComp),
                rs.getString("anchor_event_id"),
                anchorOffset,
                rs.getString("assigned_slot_id"),
                assignedDateStr == null ? null : LocalDate.parse(assignedDateStr),
                rs.getString("notes"),
                rs.getString("project_id"),
                deadlineStr == null ? null : LocalDate.parse(deadlineStr),
                columnOrNull(rs, "anchor_project_id"),
                SqlDates.parseDateTime(rs.getString("created_at")));
    }

    private static String columnOrNull(ResultSet rs, String column) throws SQLException {
        try {
            return rs.getString(column);
        } catch (SQLException e) {
            return null;
        }
    }
}
