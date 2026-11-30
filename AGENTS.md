# Repository Guidelines

## Project Structure & Module Organization

Luma has a running Android multi-module implementation. Product and architecture documents live under `docs/`; local contributor skills live under `.agents/`:

- `docs/prd/`: Product requirement documents (`v1.0.0.md`, `v1.0.1.md`).
- `docs/prototype/`: Interactive HTML prototype (`v1.0.0.html`) and approved design direction (`direction-approved.md`).
- `docs/database/`: Local SQLite schema (`schema.sql`) and design documentation (`database-design.md`).
- `docs/develop/archive/android-implementation-guide.md`: Archived phased Android implementation plan (the Gradle multi-module layout it defined is now built; `docs/develop/plan/` is kept empty for the next plan).
- `.agents/skills/`: Project-local Codex skills (such as `database-schema-designer`).

## Build, Test, and Development Commands

The Gradle wrapper (Gradle 9.6.0) is committed; toolchain is AGP 9.5.2, Kotlin 2.4.10, compileSdk 37, JDK 17+.

- `./gradlew assembleDebug`: build the debug APK.
- `./gradlew installDebug`: build and install on the connected device.
- `./gradlew testDebugUnitTest`: run JVM unit tests.
- `sqlite3 :memory: < docs/database/schema.sql`: Validate `STRICT` table definitions, indexes, and triggers against SQLite 3.37+.
- `python docs/database/verify_migrations.py`: check schema.sql against Migrations.kt (run after any schema edit).
- Open `docs/prototype/v1.0.0.html` in a browser to inspect the approved camera and gallery UI flows.

## Coding Style & Naming Conventions

- **SQLite**: Target SQLite 3.37+ (`STRICT` tables, `WAL` mode, UTC epoch millisecond timestamps). Logical references are enforced by application code rather than SQL `FOREIGN KEY` constraints.
- **Planned Android Stack**: Kotlin, Jetpack Compose (Material 3 with custom `LumaTheme` tokens), Kotlin DSL (`build.gradle.kts`), and `gradle/libs.versions.toml`.
- **Module Boundaries**: `:feature:*` modules may depend only on `:core:*` and `:service:*` and must never depend on each other; `:core:*` never depends on `:feature:*` or `:service:*`; navigation is coordinated in `:app`.
- **File Layout**: one entity/DAO/repository per file, grouped by domain subpackage (`media`, `camera`, `work`); no aggregate files such as `Models.kt` or `Daos.kt`.
- **i18n**: No user-facing literals in Kotlin. Each module keeps English in `res/values/strings.xml` and Chinese in `res/values-zh/strings.xml`. Core layers throw `LumaException(LumaError.X)` and persist the code (e.g. `creative_work.error_message`); UI translates via `core:ui` helpers (`localizedName()`, `localizedText()`, `storedErrorText()`), which also localize built-in cameras by `profile_key`.

## Testing Guidelines

- Run `sqlite3 :memory: < docs/database/schema.sql` and `python docs/database/verify_migrations.py` after any schema edit.
- Keep `:core:model` and `:core:common` pure Kotlin without Android framework dependencies so domain logic remains unit-testable.
- Validate camera capture, WorkManager background tasks, failure recovery, and `MediaStore` export flows against the Phase 6 checklist in `docs/develop/archive/android-implementation-guide.md`.

## Commit & Pull Request Guidelines

Git history favors Conventional Commit prefixes with scopes, such as `docs(plan): ...`, `docs(db): ...`, `docs(prototype): ...`, and `skill(database-schema-designer): ...`. Keep commit subjects concise and specific.

Pull requests should summarize the change, link the relevant PRD or implementation phase, and include screenshots or recordings for prototype or UI changes.

## Product & Architecture Constraints

- **Local-first**: No user accounts, community feeds, or backend sync. The custom camera builder is currently a local-only mock (scripted architect + procedural assets); no model networking or API-key configuration is implemented yet.
- **Non-destructive media**: Never overwrite original captured or imported files; copy picker imports into app-private storage instead of persisting temporary `content://` URIs.
