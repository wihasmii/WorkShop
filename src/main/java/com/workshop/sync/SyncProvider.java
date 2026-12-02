package com.workshop.sync;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Pluggable sync backend. The shipped provider writes encrypted snapshots to a user-owned folder.
 * A future cloud-account provider can implement the same contract without changing domain services.
 */
public interface SyncProvider {

    String id();

    SyncStatus status();

    /** Writes an encrypted snapshot. Returns the new snapshot id. */
    String push(char[] passphrase, boolean overwriteRemote) throws SyncException;

    /**
     * Pulls the latest remote snapshot into the local database.
     * @param replaceLocal when false and local data would be overwritten, throws {@link SyncConflictException}
     */
    String pull(char[] passphrase, boolean replaceLocal) throws SyncException;

    Optional<RemoteSnapshotInfo> peekRemote() throws SyncException;

    void configureFolder(Path folder) throws SyncException;
}
