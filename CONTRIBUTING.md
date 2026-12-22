# Contributing to Kairo

Thank you for helping improve Kairo. Please keep changes focused, offline-first, and easy to verify.

## Ground Rules

- **Offline-first:** Do not add `android.permission.INTERNET`, telemetry SDKs, or cloud login flows.
- **Database safety:** Any Room entity change requires a new schema version, exported schema JSON under `app/schemas/`, and an explicit non-destructive `Migration`. Never use `fallbackToDestructiveMigration()`.
- **UI & tests:** Follow the existing dark Titanium Sapphire styling and add or update unit tests for domain logic changes.

## Local Workflow

1. Fork [notdropkun/Kairo](https://github.com/notdropkun/Kairo) and create a focused branch.
2. Run local verification before opening a pull request:
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest :app:lintDebug --no-daemon
   ```
3. Keep pull requests small and describe what changed, why, and how it was tested.

## Good First Issues

New contributors can check issues labeled `good first issue` for isolated improvements such as:
- Additional syllabus validation unit tests (`ExamTemplatesCatalog`)
- Accessibility content-description polish on custom Compose controls
- Documentation clarifications and troubleshooting entries
