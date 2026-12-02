package com.workshop.db;

import com.workshop.model.CalendarEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class EventDAO {

    public void insert(CalendarEvent event) throws SQLException {
        String sql =
                """
                INSERT INTO calendar_events (id, title, event_date, start_time, end_time, notes)
                VALUES (?, ?, ?, ?, ?, ?)""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, event.getId());
            ps.setString(2, event.getTitle());
            ps.setString(3, SqlDates.formatDate(event.getEventDate()));
            ps.setString(4, SqlDates.formatTime(event.getStartTime()));
            ps.setString(5, SqlDates.formatTime(event.getEndTime()));
            ps.setString(6, event.getNotes().orElse(null));
            ps.executeUpdate();
        }
    }

    public Optional<CalendarEvent> findById(String id) throws SQLException {
        String sql = "SELECT * FROM calendar_events WHERE id = ?";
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

    public List<CalendarEvent> findByDate(LocalDate date) throws SQLException {
        String sql = "SELECT * FROM calendar_events WHERE event_date = ? ORDER BY start_time";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, SqlDates.formatDate(date));
            try (ResultSet rs = ps.executeQuery()) {
                List<CalendarEvent> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        }
    }

    public Map<String, CalendarEvent> findAllAsMap() throws SQLException {
        String sql = "SELECT * FROM calendar_events";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement st = c.prepareStatement(sql);
                ResultSet rs = st.executeQuery()) {
            Map<String, CalendarEvent> map = new HashMap<>();
            while (rs.next()) {
                CalendarEvent e = mapRow(rs);
                map.put(e.getId(), e);
            }
            return map;
        }
    }

    /** All events, chronological (for management UI and anchor pickers). */
    public List<CalendarEvent> findAllOrderedByDate() throws SQLException {
        String sql = "SELECT * FROM calendar_events ORDER BY event_date, start_time";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement st = c.prepareStatement(sql);
                ResultSet rs = st.executeQuery()) {
            List<CalendarEvent> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        }
    }

    public void update(CalendarEvent event) throws SQLException {
        String sql =
                """
                UPDATE calendar_events SET title = ?, event_date = ?, start_time = ?, end_time = ?, notes = ?
                WHERE id = ?""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, event.getTitle());
            ps.setString(2, SqlDates.formatDate(event.getEventDate()));
            ps.setString(3, SqlDates.formatTime(event.getStartTime()));
            ps.setString(4, SqlDates.formatTime(event.getEndTime()));
            ps.setString(5, event.getNotes().orElse(null));
            ps.setString(6, event.getId());
            ps.executeUpdate();
        }
    }

    public void updateDate(String id, LocalDate newDate) throws SQLException {
        String sql = "UPDATE calendar_events SET event_date = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, SqlDates.formatDate(newDate));
            ps.setString(2, id);
            ps.executeUpdate();
        }
    }

    public void delete(String id) throws SQLException {
        String sql = "DELETE FROM calendar_events WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    private static CalendarEvent mapRow(ResultSet rs) throws SQLException {
        String notes = rs.getString("notes");
        return new CalendarEvent(
                rs.getString("id"),
                rs.getString("title"),
                SqlDates.parseDate(rs.getString("event_date")),
                SqlDates.parseTime(rs.getString("start_time")),
                SqlDates.parseTime(rs.getString("end_time")),
                notes);
    }
}
