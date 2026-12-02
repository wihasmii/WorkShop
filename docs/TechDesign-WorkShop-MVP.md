# Technical Design Document: WorkShop MVP

## Overview

This document defines how to build WorkShop — a personal JavaFX desktop app
unifying a calendar and task list — using an approach suited to a Java-primary
developer with strong CS fundamentals.

---

## Recommended Approach

**Primary Approach: JavaFX desktop app with local SQLite persistence**

- **Why this works:** Stays entirely within Java; no network, no server,
  no accounts; full control over data model and UI; all tools are free
  and well-documented
- **Time to MVP:** Open-ended; build incrementally, feature by feature
- **Learning curve:** JavaFX is new territory but well-documented and
  maps naturally to Java OOP patterns
- **Cost:** $0

### Alternatives Considered

| Option | Pros | Cons | Verdict |
|--------|------|------|---------|
| **JavaFX desktop** | Native Java, full control, offline, free | Must learn JavaFX/FXML; desktop-only | ✅ Recommended |
| **Web app (Spring Boot + React)** | Cross-device; modern tooling | Backend hosting required; two languages; overkill for personal use | ❌ Too much overhead |
| **Android (Java)** | Portable | Mobile UI paradigm harder to build; no desktop parity | ❌ Wrong platform for a planning tool |
| **Swing desktop** | Zero new dependencies | Feature-frozen; no CSS styling; no hardware acceleration; dated | ❌ Legacy, not recommended for new projects |

---

## Tech Stack

| Layer | Choice | Rationale |
|-------|--------|-----------|
| Language | Java 21 | LTS release; modern features |
| UI Framework | JavaFX 21 (OpenJFX) | Actively maintained; CSS styling; property binding; hardware-accelerated rendering |
| UI Layout | FXML + Scene Builder | Separates layout from logic; visual editor available |
| Calendar Views | CalendarFX | Free, Apache 2.0; provides DayView, WeekView out of the box |
| Local Database | SQLite via `sqlite-jdbc` | Single file, zero config, no server; perfect for a single-user personal app |
| DB Access | Plain JDBC with DAO layer | Simple enough to write by hand; avoids Hibernate complexity for a small schema |
| Recurrence | `ical4j` | Implements RFC 5545 RRULE; handles recurrence without custom logic |
| Build Tool | Maven | Beginner-friendly documentation; standard dependency management |
| IDE | IntelliJ IDEA Community | Free; excellent JavaFX and Scene Builder integration |

**Total cost: $0 — all tools are free and open-source.**

---

## Project Structure

```
workshop/
├── src/
│   └── main/
│       ├── java/
│       │   └── com/workshop/
│       │       ├── Main.java                   # App entry point
│       │       ├── model/                      # Data classes (POJOs)
│       │       │   ├── CalendarEvent.java
│       │       │   ├── RecurringSlot.java
│       │       │   ├── Task.java
│       │       │   └── enums/
│       │       │       ├── TaskStatus.java     # OPEN, DONE
│       │       │       ├── Horizon.java        # DAILY, WEEKLY, EVENT_ANCHORED
│       │       │       └── Priority.java       # HIGH, MEDIUM, LOW
│       │       ├── db/                         # Database layer
│       │       │   ├── DatabaseManager.java    # Connection + schema init
│       │       │   ├── EventDAO.java
│       │       │   ├── TaskDAO.java
│       │       │   └── SlotDAO.java
│       │       ├── service/                    # Business logic
│       │       │   ├── ScheduleService.java
│       │       │   ├── TaskService.java
│       │       │   └── RecurrenceService.java
│       │       └── ui/                         # JavaFX controllers
│       │           ├── MainController.java
│       │           ├── DailyViewController.java
│       │           ├── TaskPanelController.java
│       │           ├── EventEditorController.java
│       │           └── TaskEditorController.java
│       └── resources/
│           └── com/workshop/
│               ├── fxml/                       # FXML layout files
│               │   ├── main.fxml
│               │   ├── daily-view.fxml
│               │   ├── task-panel.fxml
│               │   ├── event-editor.fxml
│               │   └── task-editor.fxml
│               ├── css/
│               │   └── workshop.css               # App-wide styles
│               └── workshop.db                    # SQLite database (auto-created)
├── pom.xml                                     # Maven build config
└── README.md
```

---

## Data Model

### SQLite Schema

```sql
-- Recurring weekly schedule slots (the weekly template)
CREATE TABLE IF NOT EXISTS recurring_slots (
    id            TEXT PRIMARY KEY,   -- UUID
    title         TEXT NOT NULL,
    day_of_week   INTEGER NOT NULL,   -- 1=Mon ... 7=Sun
    start_time    TEXT NOT NULL,      -- "HH:MM"
    end_time      TEXT NOT NULL,      -- "HH:MM"
    is_work_block INTEGER NOT NULL DEFAULT 0  -- 1 if work block
);

-- One-off idiosyncratic calendar events
CREATE TABLE IF NOT EXISTS calendar_events (
    id          TEXT PRIMARY KEY,
    title       TEXT NOT NULL,
    event_date  TEXT NOT NULL,        -- ISO 8601: "YYYY-MM-DD"
    start_time  TEXT NOT NULL,        -- "HH:MM"
    end_time    TEXT NOT NULL,        -- "HH:MM"
    notes       TEXT
);

-- Tasks
CREATE TABLE IF NOT EXISTS tasks (
    id                  TEXT PRIMARY KEY,
    title               TEXT NOT NULL,
    status              TEXT NOT NULL DEFAULT 'OPEN',    -- OPEN, DONE
    horizon             TEXT NOT NULL,                   -- DAILY, WEEKLY, EVENT_ANCHORED
    priority            TEXT NOT NULL DEFAULT 'MEDIUM',  -- HIGH, MEDIUM, LOW
    priority_order      INTEGER,          -- manual sort order within horizon

    -- For recurring tasks
    rrule               TEXT,             -- e.g. "FREQ=DAILY" or "FREQ=WEEKLY;BYDAY=MO"
    last_completed      TEXT,             -- "YYYY-MM-DD" — drives repopulation logic

    -- For event-anchored tasks
    anchor_event_id     TEXT REFERENCES calendar_events(id) ON DELETE SET NULL,
    anchor_offset_days  INTEGER,          -- negative = before event (e.g. -2)

    -- For work block assignment
    assigned_slot_id    TEXT,             -- recurring_slots.id
    assigned_date       TEXT,             -- "YYYY-MM-DD" — specific day of assignment

    created_at          TEXT NOT NULL
);

-- Indexes
CREATE INDEX IF NOT EXISTS idx_tasks_horizon    ON tasks(horizon);
CREATE INDEX IF NOT EXISTS idx_tasks_anchor     ON tasks(anchor_event_id);
CREATE INDEX IF NOT EXISTS idx_tasks_assigned   ON tasks(assigned_date);
CREATE INDEX IF NOT EXISTS idx_events_date      ON calendar_events(event_date);
```

### Java Model Classes

```java
// model/Task.java (abbreviated)
public class Task {
    private String id;
    private String title;
    private TaskStatus status;        // OPEN, DONE
    private Horizon horizon;          // DAILY, WEEKLY, EVENT_ANCHORED
    private Priority priority;        // HIGH, MEDIUM, LOW
    private Integer priorityOrder;
    private String rrule;
    private LocalDate lastCompleted;
    private String anchorEventId;
    private Integer anchorOffsetDays;
    private String assignedSlotId;
    private LocalDate assignedDate;

    // Computed — never stored in the database
    public Optional<LocalDate> effectiveDeadline(
            Map<String, CalendarEvent> eventMap) {
        if (anchorEventId == null) return Optional.empty();
        CalendarEvent event = eventMap.get(anchorEventId);
        if (event == null) return Optional.empty();
        int offset = anchorOffsetDays != null ? anchorOffsetDays : 0;
        return Optional.of(event.getEventDate().plusDays(offset));
    }
}
```

### Key Design Decisions

**Effective deadline is computed, not stored.**
When `anchor_event_id` is set, the deadline is derived as
`event.event_date + anchor_offset_days`. When a calendar event's date changes,
all anchored task deadlines update automatically — no cascade DB update needed.

**Recurring task instances are not stored.**
A task with an `rrule` is a single DB row. `RecurrenceService` generates
instances for any requested date range programmatically. On completion,
`last_completed` is recorded and the next instance is computed from the rrule.

**Work block assignment is per-date.**
`assigned_slot_id + assigned_date` = task is in block X on day Y.
Supports future-day assignment without ambiguity.

---

## Architecture

### Layered Design

```
┌─────────────────────────────────────┐
│         UI Layer (JavaFX)            │  Controllers, FXML, CSS
│  DailyViewController                 │
│  TaskPanelController                 │
├─────────────────────────────────────┤
│         Service Layer                │  Business logic, rules
│  ScheduleService                     │
│  TaskService                         │
│  RecurrenceService                   │
├─────────────────────────────────────┤
│           DAO Layer                  │  SQL queries, mapping
│  EventDAO / TaskDAO / SlotDAO        │
├─────────────────────────────────────┤
│      SQLite (local file)             │  workshop.db
└─────────────────────────────────────┘
```

**Rule:** Controllers call Services. Services call DAOs. DAOs speak SQL.
Nothing skips a layer. Business logic is never in controllers or DAOs.

### Property Binding (Key JavaFX Concept)

JavaFX's property binding system is the reactive glue that makes the UI
update automatically when data changes:

```java
// In TaskService — expose an observable list
private final ObservableList<Task> todaysTasks =
    FXCollections.observableArrayList();

public ObservableList<Task> getTodaysTasks() {
    return todaysTasks;
}

// In DailyViewController — bind the list to the UI
taskListView.setItems(taskService.getTodaysTasks());
// Any change to todaysTasks automatically updates the ListView
// No manual refresh calls needed
```

When a calendar event's date is edited, `ScheduleService` updates the event,
then calls `taskService.notifyAnchoredTasksChanged()` which recomputes effective
deadlines and updates the observable list — the UI updates automatically.

---

## Feature Implementation

### Feature 1: Recurring Weekly Schedule

**Complexity:** Low — CRUD on `recurring_slots`

```java
// service/ScheduleService.java
public List<RecurringSlot> getSlotsForDay(DayOfWeek day) {
    return slotDAO.findByDayOfWeek(day.getValue());
}

public void createSlot(String title, DayOfWeek day,
                       LocalTime start, LocalTime end,
                       boolean isWorkBlock) {
    RecurringSlot slot = new RecurringSlot(
        UUID.randomUUID().toString(), title, day, start, end, isWorkBlock);
    slotDAO.insert(slot);
}
```

The weekly template editor is a 7-column `GridPane` (one per day) where slots
are shown as time-proportional blocks.

---

### Feature 2: Idiosyncratic Events

**Complexity:** Low — CRUD on `calendar_events`

The critical behaviour is **propagation on edit**:

```java
// service/ScheduleService.java
public void updateEventDate(String eventId, LocalDate newDate) {
    eventDAO.updateDate(eventId, newDate);
    // Anchored tasks' effectiveDeadline() now returns a different value
    // No further DB writes needed — computed at query time
    taskService.notifyAnchoredTasksChanged(eventId);
}
```

`notifyAnchoredTasksChanged` triggers a refresh of observable lists containing
event-anchored tasks, causing the UI to re-render with the updated deadline.

---

### Feature 3: Unified Daily View

**Complexity:** Medium — merging two data sources into one view

```java
// service/ScheduleService.java
public DailyAgenda buildDailyAgenda(LocalDate date) {
    DayOfWeek dow = date.getDayOfWeek();
    List<RecurringSlot> recurringSlots =
        slotDAO.findByDayOfWeek(dow.getValue());
    List<CalendarEvent> events = eventDAO.findByDate(date);
    List<Task> assignedTasks = taskDAO.findAssignedToDate(date);
    List<Task> dueTasks = taskDAO.findDueOnDate(date);
    return new DailyAgenda(date, recurringSlots, events,
                           assignedTasks, dueTasks);
}
```

The `CalendarFX` `DayView` renders the time-blocked left panel. Recurring slots
and idiosyncratic events are both added as `Entry` objects. Work block entries
have a custom CSS class (`.work-block`) for distinct visual treatment.

---

### Feature 4: Dynamic To-Do List with Horizon Layers

**Complexity:** Medium — recurrence logic is the primary challenge

```java
// service/RecurrenceService.java
public List<Task> getTasksForDate(LocalDate date) {
    List<Task> result = new ArrayList<>();

    // Event-anchored tasks whose effective deadline falls on this date
    Map<String, CalendarEvent> eventMap = eventDAO.findAllAsMap();
    taskDAO.findEventAnchored().stream()
        .filter(t -> t.effectiveDeadline(eventMap)
                      .map(d -> d.equals(date))
                      .orElse(false))
        .forEach(result::add);

    // Daily recurring tasks (appear unless completed today)
    taskDAO.findByRrule("FREQ=DAILY").stream()
        .filter(t -> !completedOnDate(t, date))
        .forEach(result::add);

    // Weekly recurring tasks (appear on their designated day of week)
    taskDAO.findByHorizon(Horizon.WEEKLY).stream()
        .filter(t -> t.getRrule() != null)
        .filter(t -> isWeeklyDueOnDate(t, date))
        .filter(t -> !completedInWeekOf(t, date))
        .forEach(result::add);

    return result;
}

// On task completion
public void completeTask(String taskId, LocalDate completionDate) {
    taskDAO.updateStatus(taskId, TaskStatus.DONE);
    taskDAO.setLastCompleted(taskId, completionDate);
    // Repopulation is automatic — RecurrenceService generates the
    // next instance dynamically when the next date is queried
}
```

**Carry-forward rule:** Incomplete recurring tasks simply reappear the next
day. No history is stored. `RecurrenceService` generates them for any queried
date as long as they haven't been completed on that specific date or week.

---

### Feature 5: Event-Anchored Tasks

**Complexity:** Low once the data model is in place

The task editor previews the computed effective deadline in real time:

```java
// In TaskEditorController.java
anchorEventCombo.valueProperty().addListener((obs, old, newEvent) -> {
    updateEffectiveDatePreview();
});
offsetSpinner.valueProperty().addListener((obs, old, newOffset) -> {
    updateEffectiveDatePreview();
});

private void updateEffectiveDatePreview() {
    CalendarEvent event = anchorEventCombo.getValue();
    int offset = offsetSpinner.getValue();
    if (event != null) {
        LocalDate effective = event.getEventDate().plusDays(offset);
        effectiveDateLabel.setText(effective.toString());
    }
}
```

---

### Feature 6: Work Block Task Assignment

**Complexity:** Low — drag-and-drop on top of existing data

```java
// In DailyViewController.java
workBlockEntry.setOnMouseDragReleased(event -> {
    String taskId = (String) event.getDragboard()
        .getContent(DataFormat.PLAIN_TEXT);
    String slotId = workBlockEntry.getId();
    taskService.assignToWorkBlock(taskId, slotId, currentDate);
});

// In TaskService.java
public void assignToWorkBlock(String taskId, String slotId,
                              LocalDate date) {
    taskDAO.updateWorkBlockAssignment(taskId, slotId, date);
    loadTasksForDate(date);  // Refresh observable list
}
```

---

### Feature 7: Task Prioritization

**Complexity:** Low — priority field + drag-to-reorder

```java
// Default sort within horizon: priority DESC, priority_order ASC
// SQL in TaskDAO
SELECT * FROM tasks
WHERE horizon = ?
ORDER BY
    CASE priority WHEN 'HIGH' THEN 1
                  WHEN 'MEDIUM' THEN 2
                  WHEN 'LOW' THEN 3 END,
    priority_order ASC;

// On manual reorder — update priority_order for all affected tasks
public void reorderTasks(Horizon horizon, List<Task> newOrder) {
    for (int i = 0; i < newOrder.size(); i++) {
        taskDAO.updatePriorityOrder(newOrder.get(i).getId(), i);
    }
}
```

---

## Key Algorithms

### Recurrence Expansion

For MVP, only `FREQ=DAILY` and `FREQ=WEEKLY` are needed. These are handled
directly without full RRULE parsing:

```java
private boolean completedOnDate(Task task, LocalDate date) {
    return date.equals(task.getLastCompleted());
}

private boolean completedInWeekOf(Task task, LocalDate date) {
    if (task.getLastCompleted() == null) return false;
    LocalDate weekStart = date.with(DayOfWeek.MONDAY);
    LocalDate weekEnd = weekStart.plusDays(6);
    LocalDate lc = task.getLastCompleted();
    return !lc.isBefore(weekStart) && !lc.isAfter(weekEnd);
}
```

Use `ical4j` if more complex RRULE patterns are needed in future versions.

### Effective Deadline Propagation

No cascade updates. Effective deadlines are always computed at query time:

```
effectiveDeadline = eventDAO.findById(task.anchorEventId).eventDate
                  + task.anchorOffsetDays
```

When an event's date is edited, the next read of any anchored task
automatically returns the updated deadline. The UI refresh is triggered by
calling `notifyAnchoredTasksChanged()` which updates observable lists.

---

## Development Setup

### Step 1: Install Tools

```bash
# Java 21 (LTS) — download from https://adoptium.net
java -version   # should show 21.x

# IntelliJ IDEA Community — https://www.jetbrains.com/idea/download
# Scene Builder (visual FXML editor) — https://gluonhq.com/products/scene-builder
```

### Step 2: pom.xml Dependencies

```xml
<dependencies>

  <!-- JavaFX -->
  <dependency>
    <groupId>org.openjfx</groupId>
    <artifactId>javafx-controls</artifactId>
    <version>21.0.2</version>
  </dependency>
  <dependency>
    <groupId>org.openjfx</groupId>
    <artifactId>javafx-fxml</artifactId>
    <version>21.0.2</version>
  </dependency>

  <!-- CalendarFX -->
  <dependency>
    <groupId>com.calendarfx</groupId>
    <artifactId>view</artifactId>
    <version>21.0.4</version>
  </dependency>

  <!-- SQLite -->
  <dependency>
    <groupId>org.xerial</groupId>
    <artifactId>sqlite-jdbc</artifactId>
    <version>3.45.1.0</version>
  </dependency>

  <!-- ical4j -->
  <dependency>
    <groupId>org.mnode.ical4j</groupId>
    <artifactId>ical4j</artifactId>
    <version>3.2.15</version>
  </dependency>

  <!-- JUnit 5 -->
  <dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>5.10.2</version>
    <scope>test</scope>
  </dependency>

</dependencies>

<build>
  <plugins>
    <plugin>
      <groupId>org.openjfx</groupId>
      <artifactId>javafx-maven-plugin</artifactId>
      <version>0.0.8</version>
      <configuration>
        <mainClass>com.workshop/com.workshop.Main</mainClass>
      </configuration>
    </plugin>
  </plugins>
</build>
```

### Step 3: App Entry Point

```java
// src/main/java/com/workshop/Main.java
public class Main extends Application {
    @Override
    public void start(Stage primaryStage) throws Exception {
        DatabaseManager.initializeSchema();  // Creates tables on first run
        FXMLLoader loader = new FXMLLoader(
            getClass().getResource("/com/workshop/fxml/main.fxml"));
        Scene scene = new Scene(loader.load(), 1200, 800);
        scene.getStylesheets().add(
            getClass().getResource("/com/workshop/css/workshop.css")
                      .toExternalForm());
        primaryStage.setTitle("WorkShop");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
```

### Step 4: Database Initialization

```java
// db/DatabaseManager.java
public class DatabaseManager {
    private static final String DB_URL = "jdbc:sqlite:workshop.db";

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    public static void initializeSchema() {
        // Execute CREATE TABLE IF NOT EXISTS statements
        // Run once on app startup — safe to call every time
    }
}
```

---

## Key Commands

```bash
mvn clean compile    # Compile the project
mvn test             # Run all unit tests
mvn javafx:run       # Launch the application
mvn package          # Build executable JAR
```

---

## Build Order

Build in this sequence. Do not skip ahead — each step depends on the previous.

- [ ] **Step 1:** Maven project setup + pom.xml with all dependencies
- [ ] **Step 2:** DatabaseManager + schema initialization (verify tables create)
- [ ] **Step 3:** Model classes (CalendarEvent, RecurringSlot, Task, enums)
- [ ] **Step 4:** DAO layer (EventDAO, SlotDAO, TaskDAO) + unit tests
- [ ] **Step 5:** Service layer (ScheduleService, TaskService, RecurrenceService) + unit tests
- [ ] **Step 6:** Daily view skeleton — FXML layout with CalendarFX DayView; hardcoded data
- [ ] **Step 7:** Wire daily view to real data from services
- [ ] **Step 8:** Task panel — horizon-layered list with priority order
- [ ] **Step 9:** Event edit → anchored task deadline propagation
- [ ] **Step 10:** Recurring task repopulation logic
- [ ] **Step 11:** Work block drag-and-drop assignment
- [ ] **Step 12:** Task editor dialog (create/edit with all fields)
- [ ] **Step 13:** Event editor dialog
- [ ] **Step 14:** Weekly schedule editor (recurring slot management)
- [ ] **Step 15:** CSS polish + keyboard shortcuts

---

## Testing Strategy

### Unit Tests (JUnit 5) — Priority 1

```java
// RecurrenceServiceTest.java — most important tests
class RecurrenceServiceTest {

    @Test
    void dailyTaskAppearsEachDay() { ... }

    @Test
    void dailyTaskDoesNotAppearAfterCompletionButReappearsNextDay() { ... }

    @Test
    void weeklyTaskAppearsOnCorrectDayOfWeek() { ... }

    @Test
    void eventAnchoredDeadlineComputedCorrectly() {
        CalendarEvent event = new CalendarEvent(..., LocalDate.of(2026, 5, 10), ...);
        Task task = new Task(...);
        task.setAnchorEventId(event.getId());
        task.setAnchorOffsetDays(-2);
        Map<String, CalendarEvent> map = Map.of(event.getId(), event);
        assertEquals(LocalDate.of(2026, 5, 8),
                     task.effectiveDeadline(map).get());
    }

    @Test
    void effectiveDeadlineUpdatesWhenEventDateChanges() {
        // Simulate event reschedule and verify deadline shifts
    }
}
```

### DAO Tests — Priority 2

Use in-memory SQLite (`:memory:`) to avoid file I/O in tests:

```java
// Set before DatabaseManager.getConnection() is called in tests:
System.setProperty("workshop.db.url", "jdbc:sqlite::memory:");
```

### Manual Verification Checkpoints

| Build Step | Manual Check |
|-----------|-------------|
| Step 2 | Delete workshop.db, restart — tables recreate correctly |
| Step 6 | Hardcoded events appear in CalendarFX DayView |
| Step 7 | Real events from DB appear in view |
| Step 9 | Edit event date → anchored task moves to new effective date |
| Step 10 | Complete daily task today → reappears tomorrow |
| Step 11 | Assign task to block → appears inside block in daily view |

---

## Cost Breakdown

| Tool | License | Cost |
|------|---------|------|
| Java 21 (OpenJDK) | GPL | $0 |
| IntelliJ IDEA Community | Apache 2.0 | $0 |
| JavaFX 21 (OpenJFX) | GPL/Classpath | $0 |
| CalendarFX | Apache 2.0 | $0 |
| sqlite-jdbc | Apache 2.0 | $0 |
| ical4j | Apache 2.0 | $0 |
| Scene Builder | Free | $0 |
| **Total** | | **$0/month** |

No hosting, no services, no subscriptions. All data is local.

---

## Risk Mitigation

| Risk | Mitigation |
|------|------------|
| CalendarFX DayView doesn't support custom task rendering inside work blocks | Use `EntryViewBase` subclassing; fall back to custom `Canvas`-based renderer if needed |
| ical4j RRULE edge cases for weekly tasks | Limit MVP rrules to `FREQ=DAILY` and `FREQ=WEEKLY;BYDAY=XX`; document unsupported patterns |
| JavaFX module system (JPMS) configuration errors | Follow OpenJFX getting-started guide exactly; module errors are well-documented |
| Scene Builder FXML drift from hand-edited Java | Use either Scene Builder or code for a given view — don't mix both approaches |

---

## AI Assistance Strategy

| Task | Best Tool |
|------|-----------|
| Architecture questions | Claude |
| JavaFX boilerplate (FXML, cell factories, drag-drop) | Claude Code or Cursor |
| SQL query writing | Claude |
| CalendarFX API usage | Claude + CalendarFX GitHub examples |
| Debugging JavaFX binding issues | Claude Code |
| RRULE syntax | ical4j documentation |

---

## MVP Completion Checklist

### Development
- [ ] Maven project builds and runs with "Hello World" JavaFX window
- [ ] SQLite schema initializes on first run
- [ ] Recurring slots CRUD working
- [ ] Calendar events CRUD working
- [ ] Tasks CRUD working (all horizons)
- [ ] Daily view renders recurring slots + events for today
- [ ] Task panel renders horizon-layered tasks for today
- [ ] Event edit propagates to anchored task effective deadline
- [ ] Recurring daily tasks repopulate after completion
- [ ] Recurring weekly tasks repopulate after completion
- [ ] Work block task assignment working
- [ ] Priority ordering and reorder working

### Quality
- [ ] All data persists across app restarts
- [ ] No crashes on a full day of normal use
- [ ] Editing an event correctly updates all anchored task deadlines
- [ ] Recurrence correct across a 4-week test period

---

*Technical Design for: WorkShop*
*Stack: Java 21 + JavaFX + SQLite + CalendarFX + ical4j*
*Cost: $0/month*
*Created: April 2026*
*Status: Ready for development*
*Owner: Personal project*
