# WorkShop v2.3 — Projects (plan)

Replaces the **Tasks** tab with a **Projects** surface for organizing work, while keeping Home/Schedule and unscoped task behavior intact. Implements Post-MVP pillar A “Projects & subtasks” with decisions locked below.

**Status:** Shipped (slices 7a–7f).  
**Tracker:** `MEMORY.md` → v2.3 #7 (complete)

---

## Goals

- Projects are **containers** (not glorified parent tasks).
- Nested **sub-projects** (milestones, phases) when useful, without unbounded complexity.
- **Projects tab:** navigable project list + **miscellaneous** (unscoped) tasks; toggle to show **all** tasks.
- Detail UX: click a project → **window** with children, deadline, notes, progress.
- Completion **blocked** until all children are complete; progress = children completed / children total.
- Timeline v1 = each project level and each task in a project is **backlog or event-anchored** (no repeating project work). Unscoped tasks keep today’s horizons.
- Completed projects and completed tasks **inside a project** stay in their lists, sorted to the bottom and visually marked done.
- Color system: **deferred** (can revisit later).

## Non-goals (this phase)

- Multi-project membership for a single task  
- Task→task subtask tree (hierarchy is **project nesting + tasks under a project**)  
- Project colors / themes  
- Full timeline/Gantt, dependencies, NL entry, search  
- Changing Home daily horizon semantics for unscoped tasks  

---

## Locked decisions

| Topic | Decision |
|--------|----------|
| Entity | First-class `Project` container |
| Nesting | `parent_project_id` on projects; soft max depth **3** (root → milestone → sub-milestone) |
| Task membership | At most **one** `project_id`; `NULL` = miscellaneous / unscoped |
| Unscoped tasks | Same horizons, recurrence, anchors, work blocks as today |
| Project timing | **Backlog or event-anchored only.** No recurrence. Deadline is derived from an anchor event + offset when anchored; no stored deadline when backlog |
| Tasks in a project | Same rule: horizon **`BACKLOG` or `EVENT_ANCHORED` only**. Assigning a recurring task to a project is rejected (or the form only offers those two horizons) |
| Completion | Cannot mark project `DONE` while any **direct** child project is `OPEN` or any task assigned to this project is `OPEN` |
| Progress | For a project: completed **direct child projects** + completed **tasks assigned to this project** over that total count |
| Work blocks | Tasks remain assignable (any task). *Projects themselves are not work-block entries* unless we later add that; “parent and leaf” = tasks under a project hierarchy remain assignable (no restriction by nesting) |
| Color | Deferred |
| Done items | Stay listed. **Project detail:** completed tasks sort to the bottom and are greyed / marked complete. **Projects tab:** completed projects sort to the bottom of their sibling group and are greyed / marked complete |
| Detail UI | Dedicated **dialog/stage** (“window”) on project click |
| Tab | **Projects** replaces **Tasks** tab label and primary admin surface |

### Timing (no recurrence inside projects)

Projects and tasks that belong to a project **do not repeat**.

| Kind | Timing |
|------|--------|
| Project | `BACKLOG` (no anchor) **or** `EVENT_ANCHORED` (`anchor_event_id` + `anchor_offset_days`; effective date computed at read time, same idea as tasks) |
| Task with `project_id` set | Horizon must be `BACKLOG` or `EVENT_ANCHORED` |
| Task with `project_id` null | Unchanged: all five horizons, including daily / weekly recurrence |

### Completion rules (precise)

1. A project task completes to `DONE` (one-shot). There is no `last_completed` recurrence path for project-scoped tasks.  
2. A **project** may be marked complete only if every **direct child project** is `DONE` and every **task with `project_id` = this project** is `DONE`.  
3. Completing a project does **not** auto-complete children.  
4. Delete is blocked while the project still has child projects or assigned tasks.

---

## Data model

### New table `projects`

| Column | Type | Notes |
|--------|------|--------|
| `id` | TEXT PK | UUID |
| `title` | TEXT NOT NULL | |
| `notes` | TEXT | nullable |
| `parent_project_id` | TEXT NULL FK → projects(id) ON DELETE RESTRICT | nesting |
| `anchor_event_id` | TEXT NULL FK → calendar_events(id) ON DELETE SET NULL | null = backlog |
| `anchor_offset_days` | INTEGER NULL | used only when anchored; effective deadline = event date + offset |
| `status` | TEXT NOT NULL | `OPEN` / `DONE` |
| `sort_order` | INTEGER | optional manual order among siblings |
| `created_at` | TEXT NOT NULL | |

Indexes: `parent_project_id`, `status`.

### Task change

- `tasks.project_id TEXT NULL REFERENCES projects(id) ON DELETE SET NULL`  
- Migration `user_version = 5` (next after notes = 4)  
- Backup note in `docs/PACKAGING.md` / short `docs/MIGRATION-projects-v2.3.md`

### Layers

- Model: `Project`  
- DAO: `ProjectDAO`  
- Service: `ProjectService` (create/update/delete, tree queries, completion gate, progress)  
- UI: `ProjectsTabController` + `ProjectDetailDialog` (window)  
- Controllers stay thin; **no business rules in FXML controllers**

---

## UI

### Tab: Projects (was Tasks)

```
┌─────────────────────┬──────────────────────────────────────┐
│ Projects            │ Miscellaneous tasks                  │
│  ▸ Root A           │ (or All tasks when toggled)          │
│    ▸ Milestone      │ [ ] Show all tasks                   │
│  ▸ Root B           │ table: title, horizon, priority, …   │
│ [Add project]       │ [Add task] …                         │
└─────────────────────┴──────────────────────────────────────┘
```

- Left: tree (or indented list) of projects. **Open projects first; `DONE` projects last** in each sibling group, greyed and marked complete. Click → open **detail window**.  
- Right: default **miscellaneous** (`project_id IS NULL`); toggle **Show all tasks** lists every task (show project column when all).  
- Miscellaneous one-shots still use **Recently completed** (catalog hides `DONE`). Project-scoped completed tasks stay in the project detail list instead.  
- Task create/edit: optional **Project** combo (none = misc). With a project selected, horizon choices are **Backlog** and **Event-anchored** only. Unscoped tasks keep all horizons.

### Project detail window

- Title, notes, timing (backlog, or anchor event + offset with live effective date), status, progress (`3 / 7 children`).  
- Lists: **child projects** and **tasks in this project**. Open items first; **completed items at the bottom**, greyed and marked complete (not removed).  
- Actions: edit fields, add child project, add task (pre-scoped, backlog or event-anchored), mark complete (disabled + reason if blocked).  
- No color picker in v1.

### Home / Schedule

- Unchanged for v1 except task form may show project when editing from Home.  
- Optional later: show project name in tooltip — not required for exit.

---

## Services & rules

`ProjectService`:

- `listRoots()`, `listChildren(projectId)`, `getTree()`, `create` / `update` / `complete` / `delete`  
- `progress(projectId)` → `{ completed, total }`  
- `canComplete(projectId)` → false + message if children open  
- Enforce max depth on create child  
- Prevent cycles on parent change  

`TaskService`:

- Accept/persist `project_id`  
- Reject (or strip) `DAILY` / weekly horizons when `project_id` is set  
- Catalog/misc/all list helpers for Projects tab  
- Normalize: clearing project leaves task misc and restores full horizon choices  

Timeline v1 uses project effective deadlines (anchor + offset) and task `effectiveDeadline` for items in that project.

---

## Build slices (implement in order)

| Slice | Deliverable | Verify |
|-------|-------------|--------|
| **7a** | Schema migration v5 + `Project` + `ProjectDAO` + tests | `./mvnw test`; backup note |
| **7b** | `ProjectService` CRUD, depth limit, completion gate, progress | unit tests for gate/progress/nesting |
| **7c** | Task `project_id` wiring; project tasks limited to backlog / event-anchored | misc vs scoped create/edit |
| **7d** | Projects tab shell: tree (done last, greyed) + misc/all toggle; retire Tasks tab | manual navigation |
| **7e** | Project detail window (notes, anchor/backlog, children with done-at-bottom styling, progress, complete) | manual + gate message |
| **7f** | Docs: `MEMORY`, Plan Post-MVP #7, `testing.md`, migration doc | checklist |

**Exit criteria**

- Can nest projects (≤3), assign tasks to one project or leave misc.  
- Cannot complete a project while a direct child project or an assigned task is still `OPEN`.  
- Progress reflects completed children counts.  
- Completed projects and completed project tasks remain visible, sorted last, and marked done.  
- Projects tab replaces Tasks; misc + all-tasks toggle works.  
- Detail window shows tasks, backlog or event-anchored timing, and notes.  
- No repeating project or project task.  
- `./mvnw test` green; no schema change without migration/backup docs.

---

## Risks

| Risk | Mitigation |
|------|------------|
| Nested projects + completion rules hard to explain | Direct-child progress; clear “blocked by …” message |
| Moving a recurring task into a project | Service rejects non-backlog / non-anchored horizons when `project_id` is set |
| Tab rename breaks muscle memory | Same slot in tab bar; misc list preserves old “task admin” |
| Depth abuse | Max depth 3 enforced in service |
| Color later needs schema | Add nullable `color` column only when chosen — not now |

---

## Open (non-blocking; settle at implement if needed)

- Delete: block if non-empty vs confirm cascade — **default: block if any child project or scoped task exists**.  
- Detail = modal `Dialog` vs non-modal `Stage` — **default: modal Dialog** sized large enough for lists.  
- Whether “all tasks” includes recently completed miscellaneous one-shots — **default: no** (misc catalog hides `DONE`; project-scoped `DONE` tasks stay inside the project list).

---

## Approval

Approve this plan (or note edits) before coding. Implementation should follow slices **7a → 7f** one at a time with `./mvnw test` after each.
