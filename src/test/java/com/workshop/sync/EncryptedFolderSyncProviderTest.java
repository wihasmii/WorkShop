package com.workshop.sync;

import com.workshop.MemoryDbExtension;
import com.workshop.db.EventDAO;
import com.workshop.db.SyncStateDAO;
import com.workshop.model.CalendarEvent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MemoryDbExtension.class)
class EncryptedFolderSyncProviderTest {

    @TempDir Path folder;

    private EncryptedFolderSyncProvider provider;
    private EventDAO eventDAO;

    @BeforeEach
    void setUp() throws Exception {
        provider = new EncryptedFolderSyncProvider(new SyncStateDAO(), new SnapshotExchange());
        eventDAO = new EventDAO();
        provider.configureFolder(folder);
    }

    @Test
    void pushThenPullRestoresEvents() throws Exception {
        eventDAO.insert(
                new CalendarEvent(
                        "e1",
                        "Dentist",
                        LocalDate.of(2026, 11, 12),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null));
        char[] pass = "sync-pass-ok".toCharArray();
        String id = provider.push(pass, false);
        assertTrue(folder.resolve(EncryptedFolderSyncProvider.SNAPSHOT_NAME).toFile().exists());

        eventDAO.delete("e1");
        assertTrue(eventDAO.findById("e1").isEmpty());

        String pulled = provider.pull(pass, true);
        assertEquals(id, pulled);
        assertEquals("Dentist", eventDAO.findById("e1").orElseThrow().getTitle());
    }

    @Test
    void pushConflictWhenRemoteDifferWithoutOverwrite() throws Exception {
        char[] pass = "sync-pass-ok".toCharArray();
        eventDAO.insert(
                new CalendarEvent(
                        "e1",
                        "A",
                        LocalDate.of(2026, 11, 12),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null));
        provider.push(pass, false);

        eventDAO.insert(
                new CalendarEvent(
                        "e2",
                        "B",
                        LocalDate.of(2026, 11, 13),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        null));
        // Direct second push without overwrite should conflict because remote id differs after we
        // manually change stored last_snapshot_id.
        new SyncStateDAO()
                .upsert(
                        new SyncStateDAO.SyncState(
                                EncryptedFolderSyncProvider.PROVIDER_ID,
                                folder.toString(),
                                "not-the-remote-id",
                                null,
                                null,
                                0));
        assertThrows(SyncConflictException.class, () -> provider.push(pass, false));
        provider.push(pass, true);
    }
}
