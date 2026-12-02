package com.workshop.sync;

/** Raised when a push/pull would overwrite data that may still be needed. */
public final class SyncConflictException extends SyncException {

    public enum Kind {
        REMOTE_NEWER,
        LOCAL_WOULD_BE_REPLACED
    }

    private final Kind kind;

    public SyncConflictException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
