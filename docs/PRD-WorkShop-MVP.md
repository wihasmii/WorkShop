# Product Requirements Document: WorkShop MVP

## Overview

**Product Name:** WorkShop (working title)
**Problem Statement:** Existing calendar and task management tools are siloed,
forcing manual coordination between them that creates overhead and defeats the
purpose of time management. A unified system where tasks are aware of the
calendar — and respond to changes in it — does not exist in a form suited to
personal, offline use.
**MVP Goal:** A functional personal desktop app that replaces the need for any
external calendar or to-do tool for day-to-day and week-to-week planning.
**Target Launch:** Personal discretion — done when it feels right to use daily.

---

## Target User

**Who:** Yourself — a CS-background developer with strong fundamentals,
building a personal productivity tool for daily use.
**Problem:** No integration between time-bound events (calendar) and
action-oriented tasks (to-do list); idiosyncratic events create tasks whose
deadlines aren't tracked; recurring work structure isn't linked to task
planning.
**Current Solution:** Separate calendar and to-do tools with manual
coordination between them.
**Why Switch:** This app eliminates the coordination layer entirely by treating
the calendar and task list as one unified system.

---

## User Journey

**The Story:**
You open WorkShop in the morning. The daily view shows your recurring weekly
schedule (e.g. 9–11am Deep Work block, 2pm recurring standup) merged with any
idiosyncratic events for today (e.g. a dentist appointment at 4pm). Your task
list is organized by horizon — tasks due today appear at the top, weekly tasks
below, and event-anchored tasks (e.g. "prep for dentist forms — due 1 day
before appointment") are shown in relation to their anchor event. You drag a
task into your 9–11am work block. At the end of the week, recurring tasks
repopulate automatically. When next week's dentist appointment gets rescheduled,
the prep task's deadline shifts with it — no manual update needed.

**Key Touchpoints:**
1. **App open:** Daily view loads showing today's merged schedule + task list
2. **Morning planning:** Review today's work blocks and prioritize tasks into them
3. **Task completion:** Cross off tasks; recurring ones repopulate on schedule
4. **Event change:** Edit a calendar event; anchored tasks update automatically
5. **Weekly review:** Switch to weekly view to see full horizon and plan ahead

---

## MVP Features

### Core Features (Must Have) ✅

#### 1. Recurring Weekly Schedule
- **Description:** A persistent weekly template defining regular commitments
  and named work blocks (e.g. "Deep Work — Mon/Wed/Fri 9–11am", "Admin —
  Fri 2–3pm"). These repeat every week automatically.
- **User Value:** Establishes the fixed structure of the week without
  re-entering it. Work blocks become containers that tasks can be assigned to.
- **Success Criteria:**
  - User can define recurring events by day-of-week and time
  - User can designate any recurring slot as a "work block"
  - Weekly template renders correctly in the daily and weekly views
  - Recurring events persist across weeks without manual re-entry
- **Priority:** P0 — Critical

#### 2. Idiosyncratic Events
- **Description:** One-off events scheduled at any specific future date/time
  (e.g. "dentist appointment — April 22 at 3pm", "project deadline — May 1").
  These appear on the calendar on their scheduled day and do not recur.
- **User Value:** Captures the irregular, real-world events that shape your
  actual schedule and create dependent tasks.
- **Success Criteria:**
  - User can create, edit, and delete one-off events with a date, time, and title
  - Events appear in the daily view on their scheduled date
  - Editing an event's date/time propagates to all anchored tasks
- **Priority:** P0 — Critical

#### 3. Unified Daily View
- **Description:** A single view for a given day that merges the recurring
  weekly schedule and any idiosyncratic events into one chronological display,
  alongside the task list for that day.
- **User Value:** Eliminates the need to consult two separate systems. You see
  your full day — both time commitments and tasks — in one place.
- **Success Criteria:**
  - Daily view shows all recurring events for that day of the week
  - Daily view shows all idiosyncratic events scheduled for that date
  - Daily view shows all tasks due or assigned to that day
  - Work blocks visually contain any tasks assigned to them
  - Current time is visually indicated
- **Priority:** P0 — Critical

#### 4. Dynamic To-Do List with Horizon Layers
- **Description:** A task list organized into three explicit horizons — Daily,
  Weekly, and Event-Anchored. Tasks can be marked complete. Recurring tasks
  (daily or weekly) automatically repopulate at their defined interval after
  completion.
- **User Value:** Provides visibility across multiple time horizons in one
  place. Recurring responsibilities (e.g. "review inbox — daily") are always
  present without manual re-entry.
- **Success Criteria:**
  - User can create tasks and assign them to a horizon: Daily, Weekly, or Event-Anchored
  - Tasks can be marked complete with a single action
  - Recurring daily tasks repopulate the next day after completion
  - Recurring weekly tasks repopulate at the start of the following week
  - Incomplete recurring tasks reappear the next day with no history
  - Incomplete tasks carry forward if not completed (do not silently disappear)
- **Priority:** P0 — Critical

#### 5. Event-Anchored Tasks (Calendar-Task Coordination)
- **Description:** Tasks that have their effective deadline derived from a
  calendar event, with an optional offset (e.g. "prepare materials — 2 days
  before project deadline"). When the anchor event's date changes, the task's
  effective deadline updates automatically.
- **User Value:** This is the core integration feature. Tasks whose timing
  depends on events no longer require manual tracking or updating. The system
  maintains the relationship.
- **Success Criteria:**
  - User can create a task and link it to any idiosyncratic event
  - User can optionally set an offset (e.g. -1 day, -3 days, same day)
  - Effective deadline is computed and displayed: `event.date + offset`
  - When the anchor event's date is edited, all linked tasks' effective
    deadlines update automatically with no user action required
  - Event-anchored tasks appear in the daily view on their effective deadline date
- **Priority:** P0 — Critical

#### 6. Work Block Task Assignment
- **Description:** Named recurring time slots (work blocks) can have tasks
  assigned to them. The assignment places a task within a specific block on
  the daily view, visually indicating when the work is intended to happen.
  Tasks are assignable to work blocks on any day, present or future.
- **User Value:** Bridges the GTD task list and time-blocking approaches. A
  task isn't just "due today" — it has an intended time home within the day,
  reducing decision fatigue at execution time.
- **Success Criteria:**
  - User can assign any task to a work block on any given day (present or future)
  - Assigned tasks appear visually inside their work block in the daily view
  - A task assigned to a work block is still completable from within that block
  - Removing a task from a work block returns it to the unassigned task list for that day
- **Priority:** P0 — Critical

#### 7. Task Prioritization
- **Description:** Within each horizon layer, tasks can be ranked using a fixed
  priority scale (High / Medium / Low). Manual drag-to-reorder allows the user
  to structure workflow within a day or week.
- **User Value:** Prevents the task list from becoming an unordered pile.
  Knowing which task to do next within a work block is as important as knowing
  which tasks exist.
- **Success Criteria:**
  - User can assign a priority level (High / Medium / Low) to any task
  - Tasks within a horizon or work block are displayed in priority order by default
  - User can manually reorder tasks via drag-and-drop as an override
  - Priority order persists across sessions
- **Priority:** P0 — Critical

---

### Future Features (Not in MVP) ⏳

| Feature | Why Wait | Planned For |
|---------|----------|-------------|
| Weekly planning view | Daily view is the core loop; weekly overview is an enhancement | v2 |
| Task notes / subtasks | Adds complexity to the data model; not needed for basic use | v2 |
| Natural language task entry ("due Monday") | Nice UX polish, non-essential | v2 |
| Data export / iCal sync | Not needed for personal offline use | v2 |
| Notifications / reminders | OS integration complexity; not core to the planning model | v2 |
| Themes / visual customization | Non-functional; can be added any time | v2 |
| Search | Useful at scale; not needed initially | v2 |

---

## Success Metrics

Since this is a personal tool, success is self-assessed rather than measured
by analytics.

### Primary
- **Daily use:** App is opened and used as the primary planning tool every
  day — replacing any other calendar or task system
- **Zero coordination overhead:** No manual updating of task deadlines when
  calendar events change

### Secondary
- **Task completion rate:** Most tasks entered are eventually completed or
  deliberately deferred — nothing silently falls through the cracks
- **Reduced friction:** Planning and review feel faster than the previous
  multi-tool approach

---

## UI/UX Direction

**Design Feel:** Functional, calm, information-dense without clutter.
Inspired by Things 3's clean horizon-layered list and Sunsama's split
calendar-task panel. No gamification, no streaks, no urgency theater.

### Key Screens

1. **Daily View (Primary Screen)**
   - Purpose: The main daily workspace
   - Left panel: Time-blocked calendar showing recurring schedule +
     idiosyncratic events for today; work blocks visually distinct
   - Right panel: Task list organized by horizon (Daily → Weekly →
     Event-Anchored); tasks inside work blocks shown within their block
     on the left panel
   - Current time indicator on the calendar panel

2. **Event Editor**
   - Purpose: Create/edit idiosyncratic events
   - Fields: Title, date, time, duration
   - Shows linked tasks for that event with effective deadline preview

3. **Task Editor**
   - Purpose: Create/edit tasks
   - Fields: Title, horizon, priority, recurrence rule (if recurring),
     anchor event + offset (if event-anchored), work block assignment

4. **Weekly Schedule Editor**
   - Purpose: Define and edit the recurring weekly template
   - Grid view: days of week × time slots
   - Ability to mark any slot as a work block and name it

### Wireframe Concept

```
┌─────────────────────────────────────────────────────────┐
│  WorkShop  |  ← Mon Apr 14 →  |  [Week View]  [Settings]  │
├───────────────────────────┬─────────────────────────────┤
│  CALENDAR                 │  TASKS                      │
│                           │                             │
│  8am  ─────────────────   │  ▸ TODAY                    │
│  9am  [Deep Work Block]   │    ☐ Review inbox  [High]   │
│       │ ☐ Review inbox    │    ☐ Write tests   [High]   │
│       │ ☐ Write tests     │                             │
│  11am ─────────────────   │  ▸ THIS WEEK                │
│  12pm                     │    ☐ Weekly report [Med]    │
│  1pm  ─────────────────   │                             │
│  2pm  [Recurring Standup] │  ▸ EVENT-ANCHORED           │
│  3pm  ─────────────────   │    ☐ Prep materials         │
│  4pm  [Dentist Appt]      │       → Project deadline    │
│       │ ☐ Prep forms      │         in 2 days           │
│  5pm  ─────────────────   │                             │
└───────────────────────────┴─────────────────────────────┘
```

### Design Principles
- **Information over decoration:** Every pixel earns its place; no decorative chrome
- **Horizon clarity:** Daily, Weekly, and Event-Anchored tasks must be visually
  distinct at a glance — never a flat undifferentiated list
- **Relationship visibility:** Event-task links should be visually apparent —
  a task anchored to an event should look connected to it, not orphaned

---

## Technical Considerations

**Platform:** JavaFX desktop application (macOS/Windows/Linux via OpenJFX)
**Persistence:** Local SQLite database via `sqlite-jdbc` — single file, no server, no hosting
**Recurrence:** RRULE standard via `ical4j` library
**Calendar UI:** CalendarFX library for day/week calendar views
**Effective deadline computation:** Derived at query time from `anchorEvent.date + offset`

**Performance Goals:**
- App launch: < 2 seconds on a standard laptop
- Daily view render: < 100ms
- Event edit + task deadline propagation: < 50ms

**Data:** All data is local. No network, no sync, no accounts. Single user by design.
**Security/Privacy:** N/A — local-only, personal data, no authentication needed.

---

## Constraints & Requirements

| Constraint | Detail |
|-----------|--------|
| Budget | $0 — free tools only |
| Stack | Java + JavaFX + SQLite + CalendarFX + ical4j |
| Platform | Desktop only (JavaFX) |
| Network | None required — fully offline |
| Timeline | Open-ended; personal discretion |
| Team | Solo developer |

---

## Resolved Design Decisions

| Decision | Resolution |
|----------|-----------|
| Incomplete recurring task carry-forward | No history — tasks simply repopulate the next day clean |
| Work block assignment scope | Tasks assignable to work blocks on any day, present or future |
| Prioritization method | Fixed scale: High / Medium / Low |

---

## Risk Assessment

| Risk | Impact | Mitigation |
|------|--------|------------|
| Recurring event/task logic more complex than expected | High | Use `ical4j` — do not implement recurrence from scratch |
| Effective deadline propagation breaks on complex edits | Medium | Keep anchor relationship simple: one task → one event |
| CalendarFX doesn't support exact layout needed | Medium | CalendarFX is customizable; fall back to custom canvas if needed |
| JavaFX learning curve slows early progress | Low | Scene Builder + FXML reduces boilerplate; well-documented |

---

## MVP Completion Checklist

### Feature Complete
- [ ] Recurring weekly schedule with named work blocks
- [ ] Idiosyncratic event creation, editing, deletion
- [ ] Unified daily view (calendar + task list merged)
- [ ] Task list with Daily / Weekly / Event-Anchored horizons
- [ ] Recurring task repopulation (daily and weekly)
- [ ] Event-anchored tasks with offset and auto-propagation
- [ ] Work block task assignment visible in daily view
- [ ] Task prioritization (priority field + reorder)

### Quality
- [ ] All features work without crashes on a standard use session
- [ ] Editing an event updates all anchored task deadlines correctly
- [ ] Recurring tasks repopulate correctly across a 4-week period
- [ ] Data persists correctly across app restarts

### Done When
The app is done when it is the only tool you reach for to plan your day
and week — and you no longer need to manually coordinate between a
calendar and a task list.

---

## Next Steps

1. **Review and approve this PRD** — adjust any features or scope
2. **Proceed to Technical Design Document** — data model, architecture, class structure
3. **Set up development environment** — Java 21 + OpenJFX + SQLite + CalendarFX
4. **Build incrementally** — start with data model and daily view before adding recurrence logic

---

*Created: April 2026*
*Status: Approved — Ready for Technical Design*
*Owner: Personal project*
