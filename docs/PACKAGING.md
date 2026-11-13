# Packaging and running Nexus

## Requirements

- **JDK 21** (same major version as the build)
- **Linux** OpenJFX classifiers in `pom.xml` (`javafx.platform=linux`). For Windows or macOS, rebuild with `win` or `mac` and matching native JavaFX artifacts.

## Quick start (development)

```bash
./mvnw javafx:run
```

Use this for day-to-day work in the repo: Maven compiles, the OpenJFX plugin puts dependencies on the **module path**, and you do not need a prior `package`. See [When to use `javafx:run` vs packaged launch](#when-to-use-mvnw-javafxrun-vs-packaged-launch) below.

## Runnable distribution (`mvn package`)

Packaging assembles a **module-path** layout (not a single fat JAR). JavaFX and JPMS require native classifiers; **jlink** is not used because `ical4j` is loaded as an automatic module from `lib/ical4j.core-3.2.15.jar`.

```bash
./mvnw package
./scripts/run-nexus.sh
```

Artifacts:

| Output | Description |
|--------|-------------|
| `target/nexus-0.1.0-SNAPSHOT.jar` | Application module JAR (manifest includes version) |
| `target/dist/lib/` | Runtime dependency JARs (JavaFX, CalendarFX, SQLite, etc.) |
| `target/nexus-0.1.0-SNAPSHOT-dist.zip` | Zip with `run-nexus.sh`, `lib/`, and this doc |

After unpacking the zip:

```bash
chmod +x run-nexus.sh
./run-nexus.sh
```

### Manual launch (equivalent)

```bash
MODULE_PATH="lib/ical4j.core-3.2.15.jar:target/dist/lib/*"
java --module-path "$MODULE_PATH" -m com.nexus/com.nexus.Main
```

Use colon-separated JAR paths on Linux (expand `lib/*` in a shell loop if needed).

## jlink vs module-path

Nexus ships as a **module-path** app, not a **jlink** custom runtime.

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
| **Smoke-test the artifact users get** after `mvn package` | `./scripts/run-nexus.sh` or unpacked dist zip |
| Machine with **no Maven** (only JDK + zip) | `run-nexus.sh` from the dist zip |
| Confirm **version in the window title** (`Nexus 0.1.0-SNAPSHOT`) | Packaged launch — manifest `Implementation-Version` is written at **package**; dev `javafx:run` often shows **`Nexus dev`** via `AppInfo` |
| Reproduce a bug with the **exact** classpath layout documented for support | `run-nexus.sh` / manual `java --module-path ...` |
| Launch with **JVM flags** you will document for users (`-Dnexus.db.url`, memory, debug agents) on the same command line as production | Packaged `java` invocation (add flags to `run-nexus.sh` or your shell alias) |
| Automated **post-package** check in CI (optional) | `mvn package` then `run-nexus.sh` (headless smoke may need separate harness later) |

**You do not need `javafx:run` when** you only want to validate packaging, hand a build to another machine, or match the README/dist instructions—use `package` + `run-nexus.sh` (or the zip) instead.

Both paths use the **same** default database (`~/.nexus/nexus.db`) and application code; they differ in **how the JVM classpath/module path is assembled**, not in product behavior.

## Version

- Maven `${project.version}` (currently `0.1.0-SNAPSHOT`) is written to the JAR manifest as `Implementation-Version`.
- The window title shows **`Nexus <version>`** via `com.nexus.AppInfo`.

## Database location and backup

| Item | Value |
|------|--------|
| Default file | `~/.nexus/nexus.db` |
| JDBC override | System property `nexus.db.url` (e.g. `jdbc:sqlite:/path/to/copy.db`) |
| Tests | `jdbc:sqlite::memory:` |

**Backup before upgrades:** copy the database file while Nexus is closed:

```bash
cp ~/.nexus/nexus.db ~/.nexus/nexus.db.bak-$(date +%Y%m%d)
```

**Restore:** replace `nexus.db` with the backup (app must not be running).

Schema migrations run on startup via `SchemaMigrator` (`PRAGMA user_version`). Horizon v2: `docs/MIGRATION-horizon-v2.md`. Projects (v5): `docs/MIGRATION-projects-v2.3.md`. Backup before upgrading.

## Optional overrides

| Variable | Purpose |
|----------|---------|
| `JAVA_HOME` | JDK 21 used by `run-nexus.sh` |
| `NEXUS_LIB_DIR` | Alternate `lib` directory (default `target/dist/lib`) |
| `NEXUS_ICAL4J_JAR` | Alternate ical4j JAR path |
| `nexus.db.url` | JVM system property for JDBC URL |

Example custom DB:

```bash
java --module-path ... -Dnexus.db.url=jdbc:sqlite:$HOME/nexus-test.db -m com.nexus/com.nexus.Main
```
