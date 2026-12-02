package com.workshop.sync;

import java.time.Instant;
import java.util.Optional;

public record SyncStatus(
        String providerId,
        Optional<String> folderPath,
        Optional<String> lastSnapshotId,
        Optional<Instant> lastPushAt,
        Optional<Instant> lastPullAt,
        boolean configured) {}
