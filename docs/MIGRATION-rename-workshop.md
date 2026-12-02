# Migration: Nexus → WorkShop rename

Applies on first launch after upgrading. No `PRAGMA user_version` bump — this is a product/path rename.

## What changed

| Before | After |
|--------|--------|
| App name Nexus | **WorkShop** |
| Java package / module `com.nexus` | `com.workshop` |
| Maven `com.nexus:nexus` | `com.workshop:workshop` |
| `~/.nexus/nexus.db` | `~/.workshop/workshop.db` |
| `-Dnexus.db.url=…` | `-Dworkshop.db.url=…` (legacy property still read) |
| Sync files `nexus-snapshot.*` | `workshop-snapshot.*` (legacy names still readable) |
| Snapshot magic `NEXUSSN1` | `WKSHPSN1` (legacy magic still decryptable) |
| Scripts `run-nexus.sh` | `run-workshop.sh` |
| Linux package / desktop **Nexus** | **WorkShop** (`workshop_*.deb`, `/opt/workshop`) |

## Backup first

While the app is **closed**:

```bash
cp ~/.nexus/nexus.db ~/.nexus/nexus.db.bak-$(date +%Y%m%d)
```

## Automatic local DB copy

If `~/.workshop/workshop.db` does not exist and `~/.nexus/nexus.db` does, WorkShop **copies** the legacy DB (and wal/shm/journal sidecars when present) into the new location. The old `~/.nexus` tree is left in place so you can delete it after verifying data.

## Sync folders

Existing encrypted snapshots remain readable (legacy filename + magic). The next **Push** writes `workshop-snapshot.enc` / `.meta.json`.

## Verify

```bash
./mvnw test
./mvnw javafx:run
# optional: ls ~/.workshop/
```
