package com.workshop.sync;

import com.workshop.db.SyncStateDAO;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Default sync provider: encrypted snapshots in a user-owned folder (Dropbox, Syncthing, etc.).
 * No WorkShop backend.
 */
public final class EncryptedFolderSyncProvider implements SyncProvider {

    public static final String PROVIDER_ID = "folder-encrypted";
    public static final String SNAPSHOT_NAME = "workshop-snapshot.enc";
    public static final String META_NAME = "workshop-snapshot.meta.json";
    /** Pre-rename filenames still accepted when reading a sync folder. */
    public static final String LEGACY_SNAPSHOT_NAME = "nexus-snapshot.enc";
    public static final String LEGACY_META_NAME = "nexus-snapshot.meta.json";

    private final SyncStateDAO stateDAO;
    private final SnapshotExchange exchange;

    public EncryptedFolderSyncProvider(SyncStateDAO stateDAO, SnapshotExchange exchange) {
        this.stateDAO = stateDAO;
        this.exchange = exchange;
    }

    @Override
    public String id() {
        return PROVIDER_ID;
    }

    @Override
    public SyncStatus status() {
        try {
            Optional<SyncStateDAO.SyncState> state = stateDAO.find();
            if (state.isEmpty()) {
                return new SyncStatus(PROVIDER_ID, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), false);
            }
            SyncStateDAO.SyncState s = state.get();
            return new SyncStatus(
                    s.providerId(),
                    Optional.ofNullable(s.folderPath()),
                    Optional.ofNullable(s.lastSnapshotId()),
                    Optional.ofNullable(s.lastPushAt()),
                    Optional.ofNullable(s.lastPullAt()),
                    s.folderPath() != null && !s.folderPath().isBlank());
        } catch (SQLException e) {
            return new SyncStatus(PROVIDER_ID, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), false);
        }
    }

    @Override
    public void configureFolder(Path folder) throws SyncException {
        if (folder == null) {
            throw new SyncException("Sync folder is required.");
        }
        try {
            Files.createDirectories(folder);
            SyncStateDAO.SyncState current =
                    stateDAO
                            .find()
                            .orElse(new SyncStateDAO.SyncState(PROVIDER_ID, null, null, null, null, 0));
            stateDAO.upsert(
                    new SyncStateDAO.SyncState(
                            PROVIDER_ID,
                            folder.toAbsolutePath().toString(),
                            current.lastSnapshotId(),
                            current.lastPushAt(),
                            current.lastPullAt(),
                            current.localRevision()));
        } catch (IOException | SQLException e) {
            throw new SyncException("Failed to configure sync folder", e);
        }
    }

    @Override
    public Optional<RemoteSnapshotInfo> peekRemote() throws SyncException {
        Path folder = requireFolder();
        Path meta = resolveExisting(folder, META_NAME, LEGACY_META_NAME);
        Path enc = resolveExisting(folder, SNAPSHOT_NAME, LEGACY_SNAPSHOT_NAME);
        if (meta == null || enc == null) {
            return Optional.empty();
        }
        try {
            SnapshotPayload header = SnapshotJson.fromJson(Files.readString(meta, StandardCharsets.UTF_8));
            return Optional.of(
                    new RemoteSnapshotInfo(header.snapshotId(), header.exportedAt(), header.schemaVersion()));
        } catch (IOException e) {
            throw new SyncException("Failed to read remote snapshot metadata", e);
        }
    }

    @Override
    public String push(char[] passphrase, boolean overwriteRemote) throws SyncException {
        requirePassphrase(passphrase);
        Path folder = requireFolder();
        Optional<RemoteSnapshotInfo> remote = peekRemote();
        SyncStateDAO.SyncState state = loadState();
        if (!overwriteRemote && remote.isPresent()) {
            boolean differentId =
                    state.lastSnapshotId() != null
                            && !remote.get().snapshotId().equals(state.lastSnapshotId());
            boolean remoteNewer =
                    state.lastPullAt() != null
                            && remote.get().exportedAt().isAfter(state.lastPullAt())
                            && (state.lastPushAt() == null
                                    || remote.get().exportedAt().isAfter(state.lastPushAt()));
            if (differentId || remoteNewer) {
                throw new SyncConflictException(
                        SyncConflictException.Kind.REMOTE_NEWER,
                        "Remote snapshot differs from this device. Confirm overwrite to push.");
            }
        }

        SnapshotPayload payload = exchange.exportAll();
        byte[] plain = SnapshotJson.toJson(payload).getBytes(StandardCharsets.UTF_8);
        byte[] cipher = SnapshotCrypto.encrypt(plain, passphrase);
        Path enc = folder.resolve(SNAPSHOT_NAME);
        Path meta = folder.resolve(META_NAME);
        Path backupDir = Path.of(System.getProperty("user.home"), ".workshop", "backups");
        try {
            if (Files.isRegularFile(enc)) {
                Files.createDirectories(backupDir);
                Files.copy(
                        enc,
                        backupDir.resolve("workshop-snapshot-" + Instant.now().toEpochMilli() + ".enc"));
            }
            Files.write(enc, cipher);
            // Meta is plaintext ids/timestamps only — never the passphrase or DEK.
            SnapshotPayload metaOnly =
                    new SnapshotPayload(
                            payload.formatVersion(),
                            payload.schemaVersion(),
                            payload.snapshotId(),
                            payload.exportedAt(),
                            java.util.List.of(),
                            java.util.List.of(),
                            java.util.List.of(),
                            java.util.List.of());
            Files.writeString(meta, SnapshotJson.toJson(metaOnly), StandardCharsets.UTF_8);
            Instant now = Instant.now();
            stateDAO.upsert(
                    new SyncStateDAO.SyncState(
                            PROVIDER_ID,
                            folder.toString(),
                            payload.snapshotId(),
                            now,
                            state.lastPullAt(),
                            0));
            return payload.snapshotId();
        } catch (IOException | SQLException e) {
            throw new SyncException("Failed to push snapshot", e);
        }
    }

    @Override
    public String pull(char[] passphrase, boolean replaceLocal) throws SyncException {
        requirePassphrase(passphrase);
        Path folder = requireFolder();
        Path enc = resolveExisting(folder, SNAPSHOT_NAME, LEGACY_SNAPSHOT_NAME);
        if (enc == null) {
            throw new SyncException("No remote snapshot found in the sync folder.");
        }
        SyncStateDAO.SyncState state = loadState();
        RemoteSnapshotInfo remoteMeta =
                peekRemote()
                        .orElseThrow(() -> new SyncException("No remote snapshot metadata found."));
        if (exchange.hasLocalData() && !replaceLocal) {
            boolean unsyncedEdits = state.localRevision() > 0;
            boolean firstJoin = state.lastSnapshotId() == null;
            boolean differentSnapshot =
                    state.lastSnapshotId() != null
                            && !state.lastSnapshotId().equals(remoteMeta.snapshotId());
            if (unsyncedEdits || firstJoin || differentSnapshot) {
                throw new SyncConflictException(
                        SyncConflictException.Kind.LOCAL_WOULD_BE_REPLACED,
                        "Pulling will replace local calendars and projects. Confirm to continue.");
            }
        }

        try {
            byte[] cipher = Files.readAllBytes(enc);
            byte[] plain = SnapshotCrypto.decrypt(cipher, passphrase);
            SnapshotPayload payload = SnapshotJson.fromJson(new String(plain, StandardCharsets.UTF_8));
            Path localBackup = Path.of(System.getProperty("user.home"), ".workshop", "backups");
            Files.createDirectories(localBackup);
            // Keep a plaintext logical backup of current local state when replacing.
            if (exchange.hasLocalData()) {
                SnapshotPayload local = exchange.exportAll();
                Files.writeString(
                        localBackup.resolve("local-before-pull-" + Instant.now().toEpochMilli() + ".json"),
                        SnapshotJson.toJson(local),
                        StandardCharsets.UTF_8);
            }
            exchange.importAll(payload);
            Instant now = Instant.now();
            stateDAO.upsert(
                    new SyncStateDAO.SyncState(
                            PROVIDER_ID,
                            folder.toString(),
                            payload.snapshotId(),
                            state.lastPushAt(),
                            now,
                            0));
            trimBackups(localBackup, 10);
            return payload.snapshotId();
        } catch (IOException | SQLException e) {
            throw new SyncException("Failed to pull snapshot", e);
        }
    }

    private SyncStateDAO.SyncState loadState() throws SyncException {
        try {
            return stateDAO
                    .find()
                    .orElse(new SyncStateDAO.SyncState(PROVIDER_ID, null, null, null, null, 0));
        } catch (SQLException e) {
            throw new SyncException("Failed to load sync state", e);
        }
    }

    private Path requireFolder() throws SyncException {
        SyncStatus status = status();
        if (status.folderPath().isEmpty()) {
            throw new SyncException("Configure a sync folder first.");
        }
        Path folder = Path.of(status.folderPath().orElseThrow());
        if (!Files.isDirectory(folder)) {
            throw new SyncException("Sync folder does not exist: " + folder);
        }
        return folder;
    }

    private static void requirePassphrase(char[] passphrase) throws SyncException {
        if (passphrase == null || passphrase.length < 8) {
            throw new SyncException("Passphrase must be at least 8 characters.");
        }
    }

    private static Path resolveExisting(Path folder, String preferred, String legacy) {
        Path modern = folder.resolve(preferred);
        if (Files.isRegularFile(modern)) {
            return modern;
        }
        Path old = folder.resolve(legacy);
        return Files.isRegularFile(old) ? old : null;
    }

    private static void trimBackups(Path dir, int keep) throws IOException {
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".enc")
                            || p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                    .skip(keep)
                    .forEach(
                            p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                    // best-effort cleanup
                                }
                            });
        }
    }
}
