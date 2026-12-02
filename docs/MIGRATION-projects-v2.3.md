# Migration: Projects (v2.3 slice 7a)

Applies automatically on app start via `DatabaseManager.initializeSchema()` → `SchemaMigrator`.

| `user_version` | Change |
|----------------|--------|
| **5** | `projects` table; `tasks.project_id` (nullable, `ON DELETE SET NULL`) |
| **6** | nullable `deadline` on `tasks` and `projects` (fixed date when not anchored) |
| **7** | `projects.color` on the root project (cool palette; one bar on tasks) |
| **8** | `sync_state` table for encrypted snapshot sync metadata |
| **9** | `slot_groups` + `recurring_slots.group_id` |
| **10** | `anchor_project_id` on tasks and projects |

Earlier versions: `docs/MIGRATION-horizon-v2.md` (2–4).

## Backup first (real DB)

While WorkShop is **closed**:

```bash
cp ~/.workshop/workshop.db ~/.workshop/workshop.db.bak-$(date +%Y%m%d)
```

See also `docs/PACKAGING.md`.

## What changes

New `projects` rows store a title, optional notes, optional parent (`ON DELETE RESTRICT`), optional event anchor + offset, status `OPEN`/`DONE`, sort order, and `created_at`.

Existing tasks gain `project_id` (null means miscellaneous). The task form and project detail window assign it. Deleting an anchor event clears `projects.anchor_event_id`. Deleting a parent project that still has child projects is rejected by the database. `ProjectService` also refuses delete while assigned tasks remain.

A deadline may be a stored date, or an anchor event plus offset. While an anchor is set, the effective date is the event date plus offset and the stored date is ignored. Clearing the anchor keeps the current effective date as the stored deadline.

`projects.color` stores the root project's palette name (`EMERALD`, `TEAL`, `CYAN`, `SKY`, `BLUE`, `INDIGO`, `VIOLET`, `MAGENTA`, `PINK`). A stored `FOREST` or `GREEN` is read as `EMERALD`. Nested projects leave it empty. The bar before a task title uses the outermost project's color.

`sync_state` holds folder path, last snapshot id, and push/pull times for encrypted folder sync. The passphrase is never stored in the database or the sync folder.
