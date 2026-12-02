# Sync SPI (encrypted snapshots)

WorkShop stays **offline-first**. Devices converge by exchanging an **encrypted logical snapshot** through a store the user already has. There is no WorkShop-operated backend in the default path.

## Providers

| Provider | Status | Transport |
|----------|--------|-----------|
| `folder-encrypted` (`EncryptedFolderSyncProvider`) | Shipped | User-chosen folder (Dropbox / Syncthing / Drive / WebDAV mount) |
| Cloud account | Pluggable later | Same ciphertext blob; different `SyncProvider` implementation |

Implement `com.workshop.sync.SyncProvider` and construct `SyncService` with that provider to swap backends without changing calendars/projects domain code.

## Passphrase

- Chosen on the first device; **re-entered on every other device**.
- Never written to the sync folder or to `sync_state`.
- Snapshot encryption: PBKDF2-HMAC-SHA256 → KEK wraps a random AES-256 DEK → AES-GCM payload (`SnapshotCrypto`).

## Files in the sync folder

| File | Contents |
|------|----------|
| `workshop-snapshot.enc` | Encrypted full export (events, slots, projects, tasks) |
| `workshop-snapshot.meta.json` | Public metadata only (snapshot id, timestamps, schema version) |

## Conflict policy (v1)

Whole-snapshot **last-writer-wins** with an explicit confirm in the Sync dialog when:

- Push would overwrite a different/newer remote snapshot
- Pull would replace local data that may still be needed

Local backups land under `~/.workshop/backups/`.
