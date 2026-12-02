# Migration: Horizon model v2

Applies automatically on app start via `DatabaseManager.initializeSchema()` → `SchemaMigrator`.

| `user_version` | Change |
|----------------|--------|
| **2** | Split legacy `WEEKLY` → `WEEKLY_BACKLOG` / `WEEKLY_SCHEDULE` |
| **3** | Clear `rrule` on non–`WEEKLY_SCHEDULE` rows (RRULE internalized; UI uses weekday checkboxes) |
| **4** | Add `tasks.notes` (optional task description; same idea as event notes) |

## Backup first (real DB)

While WorkShop is **closed**:

```bash
cp ~/.workshop/workshop.db ~/.workshop/workshop.db.bak-$(date +%Y%m%d)
```

See also `docs/PACKAGING.md`.

## What changes

| Before (`horizon`) | Condition | After |
|--------------------|-----------|--------|
| `WEEKLY` | `rrule` contains `BYDAY=` | `WEEKLY_SCHEDULE` |
| `WEEKLY` | no `BYDAY` / null / other | `WEEKLY_BACKLOG` |
| `BACKLOG`, `DAILY`, `EVENT_ANCHORED` | — | unchanged |

`rrule` is **internal only** for `WEEKLY_SCHEDULE` (`FREQ=WEEKLY;BYDAY=…` via `WeeklyScheduleRrule`). The task form uses a weekday multi-select; other horizons store `rrule = NULL` (version 3).

## New enum values (1a)

| Horizon | Meaning |
|---------|---------|
| `BACKLOG` | General backlog (one-shot) |
| `DAILY` | Every calendar day |
| `WEEKLY_BACKLOG` | Due within the ISO week (any weekday) |
| `WEEKLY_SCHEDULE` | Selected weekdays only |
| `EVENT_ANCHORED` | Anchor event + offset |

Legacy value `WEEKLY` is rejected by `Horizon.fromDb` if migration did not run.

## Rollback

Restore the backup file over `~/.workshop/workshop.db` (app not running). There is no automatic reverse migration.

## Verify

```bash
./mvnw test
# optional: sqlite3 ~/.workshop/workshop.db "PRAGMA user_version; SELECT horizon, count(*) FROM tasks GROUP BY horizon;"
```
