# Kairo testing guide

Kairo keeps its test suite local and offline: no test contacts the network, the user's real Room/DataStore files, or release signing artifacts. Always pass `--no-daemon` to Gradle.

## Stack

| Layer | Tooling | Source set |
| --- | --- | --- |
| Pure JVM + Robolectric unit tests | JUnit4, Robolectric 4.18.1, coroutines-test | `app/src/test/` |
| Compose UI & navigation tests (JVM) | `androidx.compose.ui:ui-test-junit4`, Robolectric | `app/src/test/` |
| DI | Hilt 2.61 (`hilt-android-testing`, KSP) | `test` / `androidTest` |
| Compose Preview screenshot tests | AGP test suite `screenshotTest`, engine `0.0.1-alpha16` | `app/src/screenshotTest/` |
| Instrumented DB / E2E / screenshot tests | AndroidJUnit4, Hilt, Compose UI test, UIAutomator 2.4.1, Dropshots 0.6.0 | `app/src/androidTest/` |
| Coverage | JaCoCo 0.8.13 | `testDebugUnitTest` |

## Architecture for testability

- Production DI lives in `app/src/main/java/com/kairos/app/KairosApplication.kt`: `AppContainer` exposes the same public API (`database`, `dao`, `preferencesRepository`, `calendarRepository`, `soundEngine`, `focusCoordinator`) and is provided by `AppModule`. `KairosApplication` is `@HiltAndroidApp`, `MainActivity` is `@AndroidEntryPoint`, and `KairosViewModel` is `@HiltViewModel`.
- `app/src/test/java/com/kairos/app/TestAppModule.kt` (`@TestInstallIn`, replaces `AppModule`) provides an in-memory Room database and a unique DataStore file under `cacheDir`, so Robolectric/Hilt tests never touch real app data.
- `app/src/androidTest/java/com/kairos/app/InstrumentedTestAppModule.kt` does the same for instrumented tests; `HiltTestRunner` swaps in `HiltTestApplication`.
- `app/src/test/resources/robolectric.properties` sets `application=dagger.hilt.android.testing.HiltTestApplication` and `sdk=35` for Hilt Robolectric tests. Non-Hilt Robolectric tests use `@Config(application = Application::class, sdk = [35])`.
- Local Compose UI tests set `Settings.Global.ANIMATOR_DURATION_SCALE` to `0f` before rendering so the app's `rememberReducedMotion()` path settles immediately. Instrumented E2E/screenshot tests do the same through `InstrumentedAnimations` (restored in `@After`).

## Commands

### Local unit + Robolectric + Compose UI + navigation tests

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

- Results XML: `app/build/test-results/testDebugUnitTest/`
- HTML report: `app/build/reports/tests/testDebugUnitTest/index.html`
- Single class: `.\gradlew.bat :app:testDebugUnitTest --tests "com.kairos.app.UserPreferencesRepositoryTest" --no-daemon`

Coverage:

```powershell
.\gradlew.bat :app:jacocoTestReport --no-daemon
```

- XML: `app/build/reports/jacoco/jacocoTestReport/jacocoTestReport.xml`
- HTML: `app/build/reports/jacoco/jacocoTestReport/html/index.html`
- The report task depends on `:app:testDebugUnitTest` and uses Hilt-transformed runtime bytecode for Kotlin sources. It excludes generated-only classes.

### Compose Preview screenshot tests (JVM, no emulator)

Previews live in `app/src/screenshotTest/kotlin/com/kairos/app/ScreenshotPreviews.kt`:

- `ExamsScreen` empty state across 9 viewport sizes (`400/610/900 × 400/500/1000` dp)
- 400×500 theme/font variations (dark blue, light indigo, dark amber, light terracotta, font scale 1.5)
- `DailyAsciiArtCanvas` for all 5 bundled presets plus a gallery

Generate/update golden references (only when visuals intentionally change):

```powershell
.\gradlew.bat :app:updateDebugScreenshotTestDefaultTestSuite --no-daemon
```

Verify against references:

```powershell
.\gradlew.bat :app:testDebugScreenshotTestDefaultTestSuite --no-daemon
```

- References: `app/src/screenshotTestDefaultDebug/reference/` (commit these PNGs)
- Report: `app/build/reports/tests/testDebugScreenshotTestDefaultTestSuite/index.html`
- Previews must be date-stable. Avoid `HomeScreen` in golden previews because the daily ASCII artwork and countdown change by date; use fixed states/components instead.

### Instrumented tests (requires emulator/device)

Classes:

- `KairosDatabaseInstrumentedTest`: Room DAO transactions/guards against real on-device SQLite (in-memory)
- `KairoEndToEndTest`: onboarding → home → Exams, returning-user Home → Exams → Focus → Calendar, settings overlay, UIAutomator background/foreground check
- `KairoScreenshotTest`: Dropshots device screenshots of the Daily ASCII gallery (dark/light)
- Existing `PhaseCRoomAndBackupInstrumentedTest` and `ContinuumVisualFixture`

Build the test APK without an emulator running:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
```

On the 7.7 GB host, do not run Gradle builds while an emulator is running. Build first, then either install and run manually:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb shell am instrument -w -e class com.kairos.app.KairoEndToEndTest dev.notdropkun.kairo.review2.test/com.kairos.app.HiltTestRunner
```

or, on a machine with enough RAM, run `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon`.

Dropshots references were not yet recorded because no device/emulator was attached. Once one is available:

```powershell
.\gradlew.bat :app:recordDebugAndroidTestScreenshots --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon
```

Dropshots stores references under `app/src/androidTest/screenshots/` (default root); commit them after reviewing.

### Static checks

```powershell
.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
```

## Conventions

- No test may read or write real user Room/DataStore files; always use the Hilt test modules or a local `Room.inMemoryDatabaseBuilder`.
- Room schema JSONs and migrations are append-only; never test destructive fallback or edit historical schemas.
- Prefer visible text/content descriptions already used by the UI as selectors, and assert callbacks/preferences rather than internal state.
- Keep tests deterministic: seed fixed state, disable animator scale for Compose tests, and avoid date-dependent golden screenshots.
- The [Study methods testing report](study-methods-testing.md) records the latest local and Android 14 checks for that feature.
