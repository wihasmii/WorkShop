package com.workshop.db;

import com.workshop.model.SlotGroup;
import com.workshop.model.enums.ProjectColor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SlotGroupDAO {

    public void insert(SlotGroup group) throws SQLException {
        String sql = "INSERT INTO slot_groups (id, name, color) VALUES (?, ?, ?)";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, group.getId());
            ps.setString(2, group.getName());
            ps.setString(3, group.getColor().toDb());
            ps.executeUpdate();
        }
    }

    public void update(SlotGroup group) throws SQLException {
        String sql = "UPDATE slot_groups SET name = ?, color = ? WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, group.getName());
            ps.setString(2, group.getColor().toDb());
            ps.setString(3, group.getId());
            ps.executeUpdate();
        }
    }

    public Optional<SlotGroup> findById(String id) throws SQLException {
        String sql = "SELECT id, name, color FROM slot_groups WHERE id = ?";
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

    public List<SlotGroup> findAll() throws SQLException {
        String sql = "SELECT id, name, color FROM slot_groups ORDER BY name";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            List<SlotGroup> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        }
    }

    public void delete(String id) throws SQLException {
        String sql = "DELETE FROM slot_groups WHERE id = ?";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    private static SlotGroup mapRow(ResultSet rs) throws SQLException {
        return new SlotGroup(
                rs.getString("id"),
                rs.getString("name"),
                ProjectColor.fromDb(rs.getString("color")).orElse(ProjectColor.TEAL));
    }
}
