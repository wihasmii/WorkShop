# Packaging and running WorkShop

## Requirements

- **JDK 21** (same major version as the build) for **development** and developer zips
- **Linux** OpenJFX classifiers in `pom.xml` by default (`-Plinux`). Use `-Pwin` or `-Pmac` on those hosts for native OpenJFX artifacts.

## End-user Linux app (no terminal / no JDK)

Bundles a trimmed Java runtime (`jlink`) with the module-path app. `ical4j` stays an automatic module on the module path (so it is not linked into the JVM image). The runtime must include `java.sql.rowset` (sqlite-jdbc) and `java.scripting` (JavaFX FXML); see `scripts/package-app.sh`.

```bash
# App directory (double-click / menu after install-desktop-entry)
./scripts/package-app.sh

# Installable .deb (menu entry + /usr/bin/workshop)
WORKSHOP_PACKAGE_TYPE=deb ./scripts/package-app.sh
```

| Output | Description |
|--------|-------------|
| `target/jpackage/WorkShop/` | Runnable app image with `bin/WorkShop` and bundled `runtime/` |
| `target/jpackage/WorkShop/bin/install-desktop-entry.sh` | Writes a user `~/.local/share/applications/WorkShop.desktop` |
| `target/jpackage/workshop_*_amd64.deb` | Debian package installing under `/opt/workshop` |

Launch without Maven:

```bash
target/jpackage/WorkShop/bin/WorkShop
# or after desktop install / .deb: open "WorkShop" from the app menu
```

**Windows / macOS runway:** same script with `WORKSHOP_OS_PROFILE=win` or `mac` on a matching host (JavaFX natives are not cross-built). Installer types for those OS can wrap the same app layout later.

## Quick start (development)

```bash
./mvnw javafx:run
```

Use this for day-to-day work in the repo: Maven compiles, the OpenJFX plugin puts dependencies on the **module path**, and you do not need a prior `package`. See [When to use `javafx:run` vs packaged launch](#when-to-use-mvnw-javafxrun-vs-packaged-launch) below.

## Runnable distribution (`mvn package`)

Packaging assembles a **module-path** layout (not a single fat JAR). JavaFX and JPMS require native classifiers; **jlink** is not used because `ical4j` is loaded as an automatic module from `lib/ical4j.core-3.2.15.jar`.

```bash
./mvnw package
./scripts/run-workshop.sh
```

Artifacts:

| Output | Description |
|--------|-------------|
| `target/workshop-0.1.0-SNAPSHOT.jar` | Application module JAR (manifest includes version) |
| `target/dist/lib/` | Runtime dependency JARs (JavaFX, CalendarFX, SQLite, etc.) |
| `target/workshop-0.1.0-SNAPSHOT-dist.zip` | Zip with `run-workshop.sh`, `lib/`, and this doc |

After unpacking the zip:

```bash
chmod +x run-workshop.sh
./run-workshop.sh
```

### Manual launch (equivalent)

```bash
MODULE_PATH="lib/ical4j.core-3.2.15.jar:target/dist/lib/*"
java --module-path "$MODULE_PATH" -m com.workshop/com.workshop.Main
```

Use colon-separated JAR paths on Linux (expand `lib/*` in a shell loop if needed).

## jlink vs module-path

WorkShop ships as a **module-path** app, not a **jlink** custom runtime.

| | **jlink** (not used) | **Module-path** (this project) |
|--|----------------------|--------------------------------|
| **What it builds** | A trimmed `bin/java` + `lib/` runtime containing only selected JDK modules and linked app modules | A normal JDK 21 install plus a folder of JARs (`target/dist/lib/`, app module, ical4j) |
| **End-user install** | Often “unpack and run” without a full JDK | Requires **JDK 21** on the machine |
| **Size** | Smaller JVM footprint (only linked modules) | Full JDK + ~14 dependency JARs + ical4j |
| **Why we skip jlink** | `jlink` only links **proper modular** artifacts. `ical4j` is a legacy JAR on the module path as an **automatic module** (`lib/ical4j.core-3.2.15.jar` → module name `ical4j.core`). That layout is rejected when building a jlink image. JavaFX also needs platform-native classifiers, which complicates a single cross-platform image. | Matches how the app already runs under JPMS (`module-info.java`, `javafx-maven-plugin` `MODULEPATH`). Build stays simple and matches the dist zip. |

**Maven `system` scope vs automatic module (both apply to ical4j here):**

- **`scope>system`** in `pom.xml` means Maven resolves ical4j from a **fixed path** (`lib/ical4j.core-3.2.15.jar`), not from the usual dependency copy into `target/dist/lib/`. The launcher script adds that JAR explicitly.
- **Automatic module** means the JAR has no `module-info.class`; the JVM derives the module name from the file name (or `Automatic-Module-Name` in the manifest). CalendarFX requires `ical4j.core`; upstream’s default name is `org.mnode.ical4j.core`, so the repo uses a **renamed** JAR to align names.

To use jlink later you would need a linkable modular ical4j (or a different recurrence dependency story) and a platform-specific JavaFX link step—reasonable post-MVP packaging work, not required for MVP.

## When to use `./mvnw javafx:run` vs packaged launch

| Situation | Prefer |
|-----------|--------|
| Editing Java/FXML/CSS in the repo; fast compile-and-run loop | `./mvnw javafx:run` |
| IDE “Run” that delegates to Maven / same module path as dev | `javafx:run` (or IDE equivalent) |
| **Smoke-test the artifact users get** after `mvn package` | `./scripts/run-workshop.sh` or unpacked dist zip |
| Machine with **no Maven** (only JDK + zip) | `run-workshop.sh` from the dist zip |
| Confirm **version in the window title** (`WorkShop 0.1.0-SNAPSHOT`) | Packaged launch — manifest `Implementation-Version` is written at **package**; dev `javafx:run` often shows **`WorkShop dev`** via `AppInfo` |
| Reproduce a bug with the **exact** classpath layout documented for support | `run-workshop.sh` / manual `java --module-path ...` |
| Launch with **JVM flags** you will document for users (`-Dworkshop.db.url`, memory, debug agents) on the same command line as production | Packaged `java` invocation (add flags to `run-workshop.sh` or your shell alias) |
| Automated **post-package** check in CI (optional) | `mvn package` then `run-workshop.sh` (headless smoke may need separate harness later) |

**You do not need `javafx:run` when** you only want to validate packaging, hand a build to another machine, or match the README/dist instructions—use `package` + `run-workshop.sh` (or the zip) instead.

Both paths use the **same** default database (`~/.workshop/workshop.db`) and application code; they differ in **how the JVM classpath/module path is assembled**, not in product behavior.

## Version

- Maven `${project.version}` (currently `0.1.0-SNAPSHOT`) is written to the JAR manifest as `Implementation-Version`.
- The window title shows **`WorkShop <version>`** via `com.workshop.AppInfo`.

## Database location and backup

| Item | Value |
|------|--------|
| Default file | `~/.workshop/workshop.db` |
| JDBC override | System property `workshop.db.url` (e.g. `jdbc:sqlite:/path/to/copy.db`) |
| Tests | `jdbc:sqlite::memory:` |

**Backup before upgrades:** copy the database file while WorkShop is closed:

```bash
cp ~/.workshop/workshop.db ~/.workshop/workshop.db.bak-$(date +%Y%m%d)
```

**Restore:** replace `workshop.db` with the backup (app must not be running).

Schema migrations run on startup via `SchemaMigrator` (`PRAGMA user_version`). Horizon v2: `docs/MIGRATION-horizon-v2.md`. Projects (v5): `docs/MIGRATION-projects-v2.3.md`. Product rename Nexus→WorkShop: `docs/MIGRATION-rename-workshop.md` (copies `~/.nexus/nexus.db` → `~/.workshop/workshop.db` when needed). Backup before upgrading.

## Optional overrides

| Variable | Purpose |
|----------|---------|
| `JAVA_HOME` | JDK 21 used by `run-workshop.sh` |
| `WORKSHOP_LIB_DIR` | Alternate `lib` directory (default `target/dist/lib`) |
| `WORKSHOP_ICAL4J_JAR` | Alternate ical4j JAR path |
| `workshop.db.url` | JVM system property for JDBC URL |

Example custom DB:

```bash
java --module-path ... -Dworkshop.db.url=jdbc:sqlite:$HOME/workshop-test.db -m com.workshop/com.workshop.Main
```
