package com.nexus.db;

import com.nexus.model.RecurringSlot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SlotDAO {

    public void insert(RecurringSlot slot) throws SQLException {
        String sql =
                """
                INSERT INTO recurring_slots (id, title, day_of_week, start_time, end_time, is_work_block)
                VALUES (?, ?, ?, ?, ?, ?)""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, slot.getId());
            ps.setString(2, slot.getTitle());
            ps.setInt(3, slot.getDayOfWeek());
            ps.setString(4, SqlDates.formatTime(slot.getStartTime()));
            ps.setString(5, SqlDates.formatTime(slot.getEndTime()));
            ps.setInt(6, slot.isWorkBlock() ? 1 : 0);
            ps.executeUpdate();
        }
    }

    public Optional<RecurringSlot> findById(String id) throws SQLException {
        String sql = "SELECT * FROM recurring_slots WHERE id = ?";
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

    public List<RecurringSlot> findByDayOfWeek(int dayOfWeek) throws SQLException {
        String sql = "SELECT * FROM recurring_slots WHERE day_of_week = ? ORDER BY start_time";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, dayOfWeek);
            try (ResultSet rs = ps.executeQuery()) {
                List<RecurringSlot> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        }
    }

    public List<RecurringSlot> findAll() throws SQLException {
        String sql = "SELECT * FROM recurring_slots ORDER BY day_of_week, start_time";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement st = c.prepareStatement(sql);
                ResultSet rs = st.executeQuery()) {
            List<RecurringSlot> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        }
    }

    public void update(RecurringSlot slot) throws SQLException {
        String sql =
                """
                UPDATE recurring_slots SET title = ?, day_of_week = ?, start_time = ?, end_time = ?, is_work_block = ?
                WHERE id = ?""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, slot.getTitle());
            ps.setInt(2, slot.getDayOfWeek());
            ps.setString(3, SqlDates.formatTime(slot.getStartTime()));
            ps.setString(4, SqlDates.formatTime(slot.getEndTime()));
            ps.setInt(5, slot.isWorkBlock() ? 1 : 0);
            ps.setString(6, slot.getId());
            ps.executeUpdate();
        }
    }

    public void delete(String id) throws SQLException {
        String sql = "DELETE FROM recurring_slots WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    private static RecurringSlot mapRow(ResultSet rs) throws SQLException {
        return new RecurringSlot(
                rs.getString("id"),
                rs.getString("title"),
                rs.getInt("day_of_week"),
                SqlDates.parseTime(rs.getString("start_time")),
                SqlDates.parseTime(rs.getString("end_time")),
                rs.getInt("is_work_block") != 0);
    }
}
