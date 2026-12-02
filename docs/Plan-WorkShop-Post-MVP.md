# WorkShop Post-MVP plan (v2)

Synthesizes PRD “Future Features” and deferred Phase 4 work (#7 recurrence depth). **Active tracker:** `MEMORY.md` → *Active phase & goal* (v2 checklist). This doc holds pillars, dependencies, and risks.

## North star (unchanged from MVP)

WorkShop remains the **single offline surface** for day/week planning: calendar structure + tasks + work blocks, with **zero manual deadline updates** when anchored events move. v2 improves **clarity of task semantics**, **navigation**, and **depth** without breaking that loop.

## Backlog map → four pillars

| Pillar | Backlog items | What it solves |
|--------|---------------|----------------|
| **A. Task model & semantics** | Horizon v2; completed one-shot tasks; task descriptions; projects & subtasks | Users think in horizons, not RRULE strings; lists match mental model; room for notes and hierarchy |
| **B. Navigation & schedule UX** | Home / dashboard; combined schedule tab | Fewer tabs; daily loop as default; events + weekly template in one place |
| **C. Presentation & affordances** | Horizon/priority icons; rich tooltips | Faster scanning; notes/deadlines visible without opening every editor |
| **D. Platform & scale** (PRD future) | Weekly planning as primary; search; export/iCal; NL entry; notifications; themes | Larger catalogs, sharing, reminders—only when daily loop is solid |

```mermaid
flowchart TB
  subgraph foundation [A Foundation]
    H[Horizon model v2]
    C[Completed one-shot filter]
    D[Task descriptions]
  end
  subgraph shell [B Shell]
    HOME[Home / dashboard]
    SCHED[Combined schedule tab]
  end
  subgraph polish [C Polish]
    COL[Horizon and priority icons]
    TIP[Rich tooltips]
  end
  subgraph depth [A Depth]
    PROJ[Projects and subtasks]
  end
  subgraph platform [D Platform]
    PLAT[Search / iCal / NL / notifications]
  end
  H --> HOME
  H --> SCHED
  H --> COL
  D --> TIP
  C --> HOME
  HOME --> SCHED
  H --> PROJ
  PROJ --> platform
  polish --> platform
  shell --> platform
```

*(Project colors, when projects ship, are the reserved place for a real color system — not v2.2.)*

## Horizon model v2 (central bet) — **shipped** (v2.0 #1)

Five explicit horizons; no free-text RRULE in the UI:

| v2 horizon | DB / enum | Behavior |
|------------|-----------|----------|
| General backlog | `BACKLOG` | No calendar due date; daily backlog column until done |
| Daily | `DAILY` | Due every calendar day until completed for that day |
| Weekly backlog | `WEEKLY_BACKLOG` | Due within the ISO week; not tied to weekdays |
| Weekly schedule | `WEEKLY_SCHEDULE` | Weekday multi-select; internal `WeeklyScheduleRrule` BYDAY |
| Event anchored | `EVENT_ANCHORED` | Unchanged; deadline derived at read time |

**Shipped pieces:** enum + `SchemaMigrator` (versions 2–3), `RecurrenceService`, `TaskFormDialog` weekday picker, daily list partitions (`Horizon.inDailyBacklogList` / `inWeeklyAnchoredList`), tests + `agent_docs/` + `docs/MIGRATION-horizon-v2.md`.

## Phased roadmap

Rough order; each phase should end with `mvn test`, manual pass on `agent_docs/testing.md`, and a short `MEMORY.md` note.

### Phase v2.0 — Semantics (model truth)

**Goal:** Task types match how you plan; lists are honest.

| # | Deliverable | Depends on | Effort |
|---|-------------|------------|--------|
| 0 | **Completed one-shot tasks** — hide `DONE` non-recurring from Tasks catalog; optional “Recently completed” (sorted by `last_completed`, cap/age-out) | — | S |
| 1 | **Horizon model v2** — **done** (enum/DB migration, recurrence, form, list grouping, docs/tests) | — | L |
| 2 | **Task descriptions** — **done** (`tasks.notes`, form editor, migration v4) | — | S |

**Exit:** You can define any task without typing RRULE; completed errands don’t clutter the catalog; notes persist.

### Phase v2.1 — Shell & schedule (navigation)

**Goal:** Open app → land in the daily loop; schedule editing in one place.

| # | Deliverable | Depends on | Effort |
|---|-------------|------------|--------|
| 3 | **Home / dashboard** — **done** (Home tab, 14-day upcoming, inline task/event; Tasks tab kept) | v2.0 lists stable | M |
| 4 | **Combined schedule tab** — **done** (`ScheduleTabController`; week/month; this/next week; event overlays) | v2.0 horizons | L |

**Exit:** Tab count drops; morning workflow is one screen; template + events edited without tab hopping.

### Phase v2.2 — Scanability (presentation)

**Goal:** See priority and horizon kind at a glance via **icons**; peek details without modals. **Do not** introduce a horizon/priority color system — colors are reserved for later **project** functionality.

| # | Deliverable | Depends on | Effort |
|---|-------------|------------|--------|
| 5 | **Horizon & priority icons** — **done** (`UiIcons`; Home/Tasks/form; no horizon palette) | v2.0 horizons | S–M |
| 6 | **Rich tooltips** — **done** (`UiTooltips` hover; notes + work-block assignments) | descriptions (#2) | S |

**Exit:** Daily view is scannable via icons; aligns with PRD density without new data concepts or project colors. **Met.**

### Phase v2.3 — Structure (depth)

**Goal:** Multi-step work under parents without breaking anchored/recurrence rules. **Met.**

| # | Deliverable | Depends on | Effort |
|---|-------------|------------|--------|
| 7 | **Projects & subtasks** — **done** (`ProjectService`, Projects tab, `ProjectDetailDialog`). Detail: `docs/Plan-WorkShop-Projects-v2.3.md` | v2.0 stable | XL |

**Settled:**

- Hierarchy is nested projects (max depth 3) plus tasks assigned to one project. Unscoped tasks stay miscellaneous.
- Each project and each project task is backlog or event-anchored. They do not repeat. Effective deadline is anchor event date plus offset, computed at read time.
- Completing a project does not complete its children. The project stays open until every direct child project and every assigned task is done.
- Progress is completed direct child projects plus completed assigned tasks, over that total.
- Tasks stay assignable to work blocks. Projects are not work-block entries.
- The Projects tab replaces Tasks. Completed projects and completed project tasks stay in their lists, last and marked done.

**Exit:** PRD “task notes / subtasks” satisfied as structure, not just a text field. **Met.**

### Phase v2.x — Platform (as needed)

Pull from PRD only when personal use demands them:

| Feature | Trigger to prioritize |
|---------|------------------------|
| **Weekly planning view (primary)** | Daily loop feels cramped for week-ahead planning |
| **Search** | Task/event count makes scrolling painful |
| **Export / iCal** | Need backup or calendar app interoperability |
| **NL task entry** | Polish after horizons are explicit (parser maps to horizon, not RRULE) |
| **Notifications** | OS reminders for blocks/deadlines |
| **Themes** | After project colors exist (post–projects); v2.2 is icons-only |

Keep **offline-first** and **no business logic in controllers** for all phases.

## What to defer or merge

| Item | Recommendation |
|------|----------------|
| Phase 4 #7 (ical4j RRULE depth) | **Superseded** by horizon v2 unless you need iCal import/export |
| Tasks tab | **Done in v2.3** — replaced by Projects. Miscellaneous tasks and Show all tasks stay on that tab |
| Drag reschedule (Phase 4 #5) | Revisit after combined schedule tab; may fit weekly strip |
| jlink / custom runtime | Independent packaging track; not blocking v2 product work |

## Suggested promotion order (if doing one slice at a time)

1. Completed one-shot filter (quick win, validates `status` + catalog UX)  
2. Horizon v2 (unblocks everything else in A and B)  
3. Task descriptions  
4. Home / dashboard  
5. Combined schedule tab  
6. Icons → tooltips  
7. Projects & subtasks — **done** (v2.3)  
8. Platform features à la carte  

## Risks & constraints

| Risk | Mitigation |
|------|------------|
| DB migration on real `~/.workshop/workshop.db` | Backup per `docs/PACKAGING.md`; scripted migration + rollback doc |
| Large UI refactor in `MainController` / tab split | Already split by tab controller—extend per tab |
| Scope creep (platform before shell) | Gate D on “daily-only use is comfortable for 2+ weeks” |
| Weekly backlog vs weekly schedule confusion | Name clearly in UI; no RRULE exposed |

## Success criteria (v2)

- **Semantic:** No user-facing RRULE; five horizons cover your real task types.  
- **Navigation:** Default open → plan today in one screen; schedule edits in one tab.  
- **Hygiene:** Completed one-shots don’t pollute the catalog.  
- **MVP promises intact:** Anchored deadlines still derived at read time; event move still refreshes tasks; recurrence rules still correct across week boundaries (tests).  

## Links

- Active checklist: `MEMORY.md` → Active phase & goal  
- MVP PRD: `docs/PRD-WorkShop-MVP.md`  
- Architecture: `AGENTS.md`, `agent_docs/code_patterns.md`  
- Testing: `agent_docs/testing.md`  

---

*v2 is active in `MEMORY.md`; check off items in the v2 checklist as slices ship.*
