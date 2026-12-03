# WorkShop

Organizational tool designed to simplify time management, routine tasks, and project timelines, by integrating your calendar with your to-do list.


**Stack:** Java 21 · JavaFX 21 · CalendarFX · SQLite · Maven

## Highlights

- Project and task deadlines are anchored to calendar events which automatically update along with the event
- Variety of horizons (Daily, Weekly, Backlog, Deadline) and priority levels for tasks
- Nested project structure with timeline visualization and color coordination
- Tasks can be added to calendar (via work blocks)
- **Encrypted snapshot sync** across devices via a folder you already use (Dropbox, Syncthing, …)—no WorkShop backend

## Overview

# Home

On the home screen you will see a to-do list, today's schedule, and a list of upcoming events in the next two weeks. The to-do list can cycle through different time horizons, and allows users to assign tasks to work blocks (time allocated to getting work done, that is flexible to present needs.) The daily schedule is derived from the weekly template and any events scheduled for today, in the top left users can select the date they would like to view.
<img width="1393" height="806" alt="Home" src="https://github.com/user-attachments/assets/e17d38c8-11ee-4f31-8d48-ce86647179b1" />


# Schedule

On the schedule screen you will see a Mon-Sun weekly calendar, to which users can add any recurring parts of their weekly schedule. These slots can be designated as work blocks which allows tasks to be assigned to them. Users can also add idiosyncratic events that do not recur. The view can cycle between this week, next week, and a monthly view
<img width="1393" height="806" alt="Schedule" src="https://github.com/user-attachments/assets/af476af1-cb63-47a0-86df-a0e303dbe652" />


# Projects

On the projects screen you will see a list of projects and a list of tasks. Projects are a collection of tasks that build towards a larger goal, projects can house tasks or sub-projects within them, all of which must be completed to mark the parent project complete. The task list will be miscellaneous by default, displaying all tasks unaffiliated with any project, but can be toggled to display all tasks.
<img width="1393" height="806" alt="Projects" src="https://github.com/user-attachments/assets/dde5b8c3-67d8-4ae5-8be1-00996416733a" />


## Run (development)

```bash
./mvnw javafx:run
```

Requires JDK 21. Tests: `./mvnw test`.

## Install on Linux (no terminal after setup)

```bash
./scripts/package-app.sh
target/jpackage/WorkShop/bin/install-desktop-entry.sh   # app menu entry
# or
WORKSHOP_PACKAGE_TYPE=deb ./scripts/package-app.sh      # installs under /opt/workshop
```

Details: [`docs/PACKAGING.md`](docs/PACKAGING.md). Windows/macOS use the same packaging runway with `-Pwin` / `-Pmac` on those hosts.

## Sync (encrypted snapshots)

1. Open **Sync…** in the app.
2. Choose a folder both devices can see.
3. Set a passphrase (min 8 characters) on the first device; enter the **same passphrase** on every other device.
4. **Push** / **Pull**. Conflicts ask before overwriting; backups go to `~/.workshop/backups/`.

The sync folder only receives ciphertext. Passphrases are never stored there. Provider SPI: [`docs/SYNC-SPI.md`](docs/SYNC-SPI.md).

## Docs

| Doc | Purpose |
|-----|---------|
| [`docs/PRD-WorkShop-MVP.md`](docs/PRD-WorkShop-MVP.md) | Product requirements |
| [`docs/TechDesign-WorkShop-MVP.md`](docs/TechDesign-WorkShop-MVP.md) | Technical design |

## Database

Default file: `~/.workshop/workshop.db`. Backup before upgrades while the app is closed:

```bash
cp ~/.workshop/workshop.db ~/.workshop/workshop.db.bak-$(date +%Y%m%d)
```
