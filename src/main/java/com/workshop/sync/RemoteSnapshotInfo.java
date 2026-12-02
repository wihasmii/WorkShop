package com.workshop.sync;

import java.time.Instant;

public record RemoteSnapshotInfo(String snapshotId, Instant exportedAt, int schemaVersion) {}
