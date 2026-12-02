package com.workshop.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

public final class SyncStateDAO {

    public record SyncState(
            String providerId,
            String folderPath,
            String lastSnapshotId,
            Instant lastPushAt,
            Instant lastPullAt,
            long localRevision) {}

    public Optional<SyncState> find() throws SQLException {
        String sql =
                """
                SELECT provider_id, folder_path, last_snapshot_id, last_push_at, last_pull_at, local_revision
                FROM sync_state WHERE id = 1""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                return Optional.empty();
            }
            return Optional.of(
                    new SyncState(
                            rs.getString("provider_id"),
                            rs.getString("folder_path"),
                            rs.getString("last_snapshot_id"),
                            parseInstant(rs.getString("last_push_at")),
                            parseInstant(rs.getString("last_pull_at")),
                            rs.getLong("local_revision")));
        }
    }

    public void upsert(SyncState state) throws SQLException {
        String sql =
                """
                INSERT INTO sync_state (
                    id, provider_id, folder_path, last_snapshot_id, last_push_at, last_pull_at, local_revision)
                VALUES (1, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    provider_id = excluded.provider_id,
                    folder_path = excluded.folder_path,
                    last_snapshot_id = excluded.last_snapshot_id,
                    last_push_at = excluded.last_push_at,
                    last_pull_at = excluded.last_pull_at,
                    local_revision = excluded.local_revision""";
        Connection c = DatabaseManager.getConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, state.providerId());
            ps.setString(2, state.folderPath());
            ps.setString(3, state.lastSnapshotId());
            ps.setString(4, state.lastPushAt() == null ? null : state.lastPushAt().toString());
            ps.setString(5, state.lastPullAt() == null ? null : state.lastPullAt().toString());
            ps.setLong(6, state.localRevision());
            ps.executeUpdate();
        }
    }

    public void bumpLocalRevision() throws SQLException {
        SyncState current =
                find().orElse(new SyncState("folder-encrypted", null, null, null, null, 0));
        upsert(
                new SyncState(
                        current.providerId(),
                        current.folderPath(),
                        current.lastSnapshotId(),
                        current.lastPushAt(),
                        current.lastPullAt(),
                        current.localRevision() + 1));
    }

    private static Instant parseInstant(String value) {
        return value == null || value.isBlank() ? null : Instant.parse(value);
    }
}
