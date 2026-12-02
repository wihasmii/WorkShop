package com.workshop.service;

import com.workshop.sync.SyncConflictException;

/** Unchecked conflict surfaced to the UI from {@link SyncService}. */
public final class SyncConflict extends ServiceException {

    private final SyncConflictException.Kind kind;

    public SyncConflict(SyncConflictException cause) {
        super(cause.getMessage(), cause);
        this.kind = cause.kind();
    }

    public SyncConflictException.Kind kind() {
        return kind;
    }
}
