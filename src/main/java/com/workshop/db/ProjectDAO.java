package com.workshop.db;

import com.workshop.model.Project;
import com.workshop.model.enums.ProjectColor;
import com.workshop.model.enums.ProjectStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ProjectDAO {

    private static final String SELECT_COLUMNS =
            """
            id, title, notes, parent_project_id, anchor_event_id, anchor_offset_days, deadline,
            status, sort_order, color, anchor_project_id, created_at""";

    public void insert(Project project) throws SQLException {
        String sql =
                """
                INSERT INTO projects (
                    id, title, notes, parent_project_id, anchor_event_id, anchor_offset_days, deadline,
                    status, sort_order, color, anchor_project_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, project, true);
            ps.executeUpdate();
        }
    }

    public void update(Project project) throws SQLException {
        String sql =
                """
                UPDATE projects SET
                    title = ?, notes = ?, parent_project_id = ?, anchor_event_id = ?,
                    anchor_offset_days = ?, deadline = ?, status = ?, sort_order = ?, color = ?,
                    anchor_project_id = ?, created_at = ?
                WHERE id = ?""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, project, false);
            ps.executeUpdate();
        }
    }

    public void delete(String id) throws SQLException {
        String sql = "DELETE FROM projects WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    public Optional<Project> findById(String id) throws SQLException {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM projects WHERE id = ?";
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

    /** Direct children. {@code parentId} null lists root projects. Open items before done. */
    public List<Project> findChildren(String parentId) throws SQLException {
        String sql =
                parentId == null
                        ? """
                        SELECT %s FROM projects
                        WHERE parent_project_id IS NULL
                        ORDER BY CASE status WHEN 'OPEN' THEN 0 ELSE 1 END,
                                 sort_order NULLS LAST, title"""
                                .formatted(SELECT_COLUMNS)
                        : """
                        SELECT %s FROM projects
                        WHERE parent_project_id = ?
                        ORDER BY CASE status WHEN 'OPEN' THEN 0 ELSE 1 END,
                                 sort_order NULLS LAST, title"""
                                .formatted(SELECT_COLUMNS);
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            if (parentId != null) {
                ps.setString(1, parentId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Project> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        }
    }

    public List<Project> findAll() throws SQLException {
        String sql =
                """
                SELECT %s FROM projects
                ORDER BY CASE status WHEN 'OPEN' THEN 0 ELSE 1 END,
                         sort_order NULLS LAST, title"""
                        .formatted(SELECT_COLUMNS);
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            List<Project> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        }
    }

    private static void bind(PreparedStatement ps, Project p, boolean includeId) throws SQLException {
        int i = 1;
        if (includeId) {
            ps.setString(i++, p.getId());
        }
        ps.setString(i++, p.getTitle());
        ps.setString(i++, p.getNotes().orElse(null));
        ps.setString(i++, p.getParentProjectId().orElse(null));
        ps.setString(i++, p.getAnchorEventId().orElse(null));
        if (p.getAnchorOffsetDays().isPresent()) {
            ps.setInt(i++, p.getAnchorOffsetDays().get());
        } else {
            ps.setNull(i++, Types.INTEGER);
        }
        ps.setString(i++, p.getDeadline().map(java.time.LocalDate::toString).orElse(null));
        ps.setString(i++, p.getStatus().toDb());
        if (p.getSortOrder().isPresent()) {
            ps.setInt(i++, p.getSortOrder().get());
        } else {
            ps.setNull(i++, Types.INTEGER);
        }
        ps.setString(i++, p.getColor().map(ProjectColor::toDb).orElse(null));
        ps.setString(i++, p.getAnchorProjectId().orElse(null));
        ps.setString(i++, SqlDates.formatDateTime(p.getCreatedAt()));
        if (!includeId) {
            ps.setString(i, p.getId());
        }
    }

    private static Project mapRow(ResultSet rs) throws SQLException {
        Integer offset = (Integer) rs.getObject("anchor_offset_days");
        Integer sortOrder = (Integer) rs.getObject("sort_order");
        String deadlineStr = rs.getString("deadline");
        String anchorProjectId;
        try {
            anchorProjectId = rs.getString("anchor_project_id");
        } catch (SQLException e) {
            anchorProjectId = null;
        }
        return new Project(
                rs.getString("id"),
                rs.getString("title"),
                rs.getString("notes"),
                rs.getString("parent_project_id"),
                rs.getString("anchor_event_id"),
                offset,
                deadlineStr == null ? null : java.time.LocalDate.parse(deadlineStr),
                ProjectStatus.fromDb(rs.getString("status")),
                sortOrder,
                ProjectColor.fromDb(rs.getString("color")).orElse(null),
                anchorProjectId,
                SqlDates.parseDateTime(rs.getString("created_at")));
    }
}
