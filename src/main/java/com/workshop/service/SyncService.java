package com.workshop.service;

import com.workshop.db.SyncStateDAO;
import com.workshop.sync.EncryptedFolderSyncProvider;
import com.workshop.sync.RemoteSnapshotInfo;
import com.workshop.sync.SnapshotExchange;
import com.workshop.sync.SyncConflictException;
import com.workshop.sync.SyncException;
import com.workshop.sync.SyncProvider;
import com.workshop.sync.SyncStatus;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

/**
 * Orchestrates sync providers. Controllers call this only — no crypto or SQL in the UI.
 */
public final class SyncService {

    private final SyncProvider provider;
    private final SyncStateDAO stateDAO;

    public SyncService() {
        this(new SyncStateDAO(), new SnapshotExchange());
    }

    public SyncService(SyncStateDAO stateDAO, SnapshotExchange exchange) {
        this.stateDAO = Objects.requireNonNull(stateDAO);
        this.provider = new EncryptedFolderSyncProvider(stateDAO, exchange);
    }

    /** Test / SPI seam: inject any {@link SyncProvider}. */
    public SyncService(SyncProvider provider, SyncStateDAO stateDAO) {
        this.provider = Objects.requireNonNull(provider);
        this.stateDAO = Objects.requireNonNull(stateDAO);
    }

    public SyncStatus status() {
        return provider.status();
    }

    public void configureFolder(Path folder) {
        try {
            provider.configureFolder(folder);
        } catch (SyncException e) {
            throw new ServiceException(e.getMessage(), e);
        }
    }

    public Optional<RemoteSnapshotInfo> peekRemote() {
        try {
            return provider.peekRemote();
        } catch (SyncException e) {
            throw new ServiceException(e.getMessage(), e);
        }
    }

    public String push(char[] passphrase, boolean overwriteRemote) {
        try {
            return provider.push(passphrase, overwriteRemote);
        } catch (SyncConflictException e) {
            throw new SyncConflict(e);
        } catch (SyncException e) {
            throw new ServiceException(e.getMessage(), e);
        }
    }

    public String pull(char[] passphrase, boolean replaceLocal) {
        try {
            return provider.pull(passphrase, replaceLocal);
        } catch (SyncConflictException e) {
            throw new SyncConflict(e);
        } catch (SyncException e) {
            throw new ServiceException(e.getMessage(), e);
        }
    }

    /** Call after local edits so pull can warn about unsynced changes. */
    public void markLocalChanged() {
        try {
            stateDAO.bumpLocalRevision();
        } catch (SQLException e) {
            throw new ServiceException("Failed to update sync revision", e);
        }
    }

    public String providerId() {
        return provider.id();
    }
}
