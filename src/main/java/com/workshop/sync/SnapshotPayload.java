package com.workshop.sync;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Logical export of all WorkShop domain rows (not a live shared SQLite file). */
public record SnapshotPayload(
        int formatVersion,
        int schemaVersion,
        String snapshotId,
        Instant exportedAt,
        List<Map<String, String>> slots,
        List<Map<String, String>> events,
        List<Map<String, String>> projects,
        List<Map<String, String>> tasks) {

    public static final int PAYLOAD_FORMAT = 1;
}
