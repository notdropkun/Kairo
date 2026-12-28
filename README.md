<p align="center">
  <img src="docs/banner.png" alt="Kairo banner showing offline focus capture, Room v10 storage, and study hub" width="920" />
</p>

<p align="center">
  <strong>Offline-first Android study workspace for students — zero cloud, zero accounts, zero telemetry.</strong>
</p>

<p align="center">
  <a href="https://github.com/notdropkun/Kairo/releases/tag/v1.3.0">
    <img src="https://img.shields.io/badge/Download-v1.3.0_APK-A5CAFF?style=for-the-badge&labelColor=101115&logo=android&logoColor=A5CAFF" alt="Download v1.3.0 APK" />
  </a>
  <img src="https://img.shields.io/badge/Android-10%E2%80%9317_(API_29%E2%80%9337)-34A87F?style=for-the-badge&labelColor=101115" alt="Android 10 to 17" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack_Compose-A5CAFF?style=for-the-badge&labelColor=101115&logo=kotlin&logoColor=A5CAFF" alt="Kotlin and Jetpack Compose" />
  <img src="https://img.shields.io/badge/Database-Room_SQLite_v10-8F9BB3?style=for-the-badge&labelColor=101115" alt="Room SQLite v10" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-F0F2F5?style=for-the-badge&labelColor=101115" alt="MIT License" />
  </a>
</p>

<p align="center">
  <a href="#visual-tour">Visual tour</a> &bull;
  <a href="#how-it-works">How it works</a> &bull;
  <a href="#quick-start">Quick start</a> &bull;
  <a href="#features">Features</a> &bull;
  <a href="#build-from-source">Build</a> &bull;
  <a href="#security-and-privacy">Security</a>
</p>

---

## Why this project

- **Midnight-safe logical day:** Keeps sessions past midnight grouped until `04:00` (configurable to exact minute) so late-night study never splits streaks.
- **Pause-tolerant lecture focus:** Tracks active YouTube and patched-client playback via `MediaSession`, pauses during paper problem-solving without losing real time, and saves timestamp bookmarks.
- **Calm, self-adapting academic planner:** Generates daily study tasks from upcoming exams, due revisions, and incomplete chapters, then carries missed work forward gently without guilt counters.
- **Private local architecture:** Declares `android.permission.INTERNET` solely for the user-initiated in-app GitHub Releases updater (`AppUpdater`), with zero accounts, cloud SDKs, or telemetry, and backs up all Room tables, attachments, and preferences through Android's system document picker.

---

## Visual tour

<p align="center">
  <img src="docs/mockups/hero.png" alt="Kairo Android app and companion widgets floating on dark titanium canvas" width="840" />
</p>

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/mockups/feature-focus.png" alt="Rotary focus dial and blended quick-step buttons" width="420" /><br />
      <sub><strong>Rotary Focus Dial</strong> — Drag 0–180m or tap blended &minus;5/+5 min detents, then hold 2s to start.</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/mockups/feature-pill.png" alt="Floating YouTube Pill overlay and timestamp bookmarks" width="420" /><br />
      <sub><strong>Floating YouTube Pill</strong> — Reads active lecture state, logs bookmarks, and checks in during solves.</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/mockups/feature-exams.png" alt="Adaptive daily study plan and two-column exam folders" width="420" /><br />
      <sub><strong>Adaptive Exam Plan</strong> — Auto-fills daily tasks and balances missed days beside exam folders.</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/mockups/feature-calendar.png" alt="Google-Calendar-inspired month grid and 7-day study curve" width="420" /><br />
      <sub><strong>Calendar &amp; Widgets</strong> — Continuous cross-week ribbons, 4 AM curve, and four launcher widgets.</sub>
    </td>
  </tr>
</table>

---

## How it works

<p align="center">
  <img src="docs/icons/ecosystem-map.png" alt="Kairo internal architecture diagram" width="860" />
</p>

```mermaid
flowchart LR
    A["FocusTimerService & MediaListener"] --> B["KairosViewModel (StateFlow)"]
    B --> C["StudyDayCalculator & Adaptive Plan"]
    B --> D["Room SQLite v10 + DataStore"]
    D --> E["Home, Focus, Exams, Calendar UI"]
    D --> F["CalendarContract & Notifications"]
    D --> G["4 Widgets & SAF Backup (.kairos)"]
```

| Surface | Source folder | Output / Store | Transport / API | Key capabilities |
| :--- | :--- | :--- | :--- | :--- |
| **App UI & Companion** | `app/src/main/java/com/kairos/app/ui` | Compose UI + Kai rig | `StateFlow` | Onboarding, Guided Tour, Home, Focus, Exams, Calendar, Split Settings |
| **Focus & Lecture Engine** | `app/src/main/java/com/kairos/app/focus` | Foreground service | `MediaSession`, `WindowManager` | Monotonic timer, Floating Pill, solving check-ins, thumbnail cache |
| **Academic & Study Core** | `app/src/main/java/com/kairos/app/domain` | Kotlin domain logic | Pure in-process | Midnight-safe grouping, missed-day adaptation, exam syllabus templates |
| **Local Persistence** | `app/src/main/java/com/kairos/app/data` | `kairos_db` (v10), `kairos_prefs` | Room, DataStore, `CalendarContract` | Non-destructive schema migrations `1..10`, OS calendar sync |
| **Backup & Notifications** | `app/src/main/java/com/kairos/app/backup`, `notifications` | `.kairos` SAF archive | SAF picker, `AlarmManager` | Complete-state local/Drive export, checksum check, adaptive alerts |
| **Home Widgets** | `app/src/main/java/com/kairos/app/widget` | 4 `AppWidgetProvider` cards | `RemoteViews` | Focus stats, Bento card, Month Calendar, Quick Start keys |

---

## Quick start

Download the signed [Kairo 1.3.0 APK](https://github.com/notdropkun/Kairo/releases/download/v1.3.0/Kairo-1.3.0.apk).

### Included vs. excluded in this repository

| Item | Status | Reason |
| :--- | :--- | :--- |
| Android source, XML layouts, widgets | Included | Core open-source application under `app/src/` |
| Bundled offline SFX, fonts, icons, voice OGGs | Included | Ready-to-build offline media in `app/src/main/res/` and `assets/` |
| Exported Room schemas (`1.json`–`10.json`) | Included | Reproducible database migrations and verification |
| Release signing keystore (`release/`) | Excluded | Private signing credentials stay local and in CI secrets |
| `local.properties` and build outputs (`build/`) | Excluded | Machine-specific Android SDK paths and generated artifacts |

### Install via ADB

```powershell
# Install signed release APK (Android 10 / API 29 or newer)
curl.exe -fL -o Kairo-1.3.0.apk https://github.com/notdropkun/Kairo/releases/download/v1.3.0/Kairo-1.3.0.apk
adb install -r Kairo-1.3.0.apk
```

Verify the download against the SHA-256 below or the `SHA256SUMS.txt` file in the release before sideloading.

**SHA-256:** `aa81aafd72a7d8e3964e0e5f84dd196ed3107e82966e42193f983f799aaa7468`

```powershell
certutil -hashfile Kairo-1.3.0.apk SHA256
```

---

## Features

### Focus & Lecture Capture
- **Rotary dial:** Drag `0–120m` (expandable to `180m`), adjust with `−5 min` / `+5 min` detents, and hold 2s to lock in.
- **Floating YouTube Pill:** Auto-detects playback across YouTube, ReVanced, Morphe, RVX, Vanced, and NewPipe with solving check-ins and bookmarks.
- **Study Day Replay (Chronograph):** Links focus sessions, lecture segments, thumbnails, and bookmarks with JSON export and per-session removal.

### Exams & Adaptive Study Plan
- **Automatic missed-day adaptation:** Populates Today's Study Plan from upcoming exams and due revisions, carrying skipped items forward cleanly without overdue clutter.
- **Verified presets & importer:** Includes CBSE Class X / XII (`2026–27`), JEE Main (`2027`), NEET UG (`2026` baseline), and a structured PDF prompt importer.
- **Four-section chapter library:** Organizes every chapter into Saved Lectures, Question Practice Logger, Mock Test Analysis, and Local Resources.

### Calendar, Widgets & Continuity
- **Continuous month grid:** Full-width Monday-first table with hairline cell borders, cross-week event ribbons, civil-date Today pill, and duplicate event filtering.
- **Four launcher widgets:** Quick-access Focus stats (`4x2`), Bento continuity (`Kairo Bento`), Month Calendar (`4x4`), and Quick Start keys (`2x1`).

### Settings & Complete Backup
- **Split Lanyard & Holo ID profile:** Physics lanyard card in compact Settings that transitions into a touch-tilting Holo card in full Settings.
- **Complete-state SAF Backup:** Saves every Room v10 row, DataStore flag, profile photo, and attached PDF/resource through Android's document picker with pre-restore rollback.

---

## Build from source

### Requirements
- **JDK 17** (Temurin recommended)
- **Android SDK** with Platform `37` and Build Tools `36.0.0` / `37.0.0`

### Commands

```powershell
# Run JVM unit tests (60 tests)
.\gradlew.bat :app:testDebugUnitTest --no-daemon

# Run Android Lint (expects 0 errors)
.\gradlew.bat :app:lintDebug --no-daemon

# Build release APK (requires local keystore env vars or release/keystore.properties)
.\gradlew.bat :app:assembleRelease --no-daemon
```

---

## Security and privacy

- **Minimal network scope:** `android.permission.INTERNET` and `android.permission.REQUEST_INSTALL_PACKAGES` are declared strictly for the user-initiated in-app GitHub Releases updater (`AppUpdater`); zero accounts, zero cloud SDKs, zero telemetry.
- **Local telemetry only:** `NotificationListenerService` and `SYSTEM_ALERT_WINDOW` stay optional and operate strictly in local memory and SQLite.
- **Verified builds:** Release APKs are built from clean tags, signed with the dedicated release certificate, and published alongside `SHA256SUMS.txt`.
- Report security issues privately as described in [SECURITY.md](SECURITY.md).

---

## Project structure

```text
Kairo/
├── .github/                  # Workflows (CI, CodeQL, signed releases), Dependabot, issue templates
├── app/
│   ├── schemas/              # Exported Room database schemas (v1–v10)
│   └── src/
│       ├── main/             # Kotlin/Compose app sources, resources, widgets, offline voice/SFX
│       ├── test/             # JVM unit tests
│       └── androidTest/      # Instrumented migration & backup round-trip tests
├── docs/
│   ├── banner.svg / .png     # Repository banner assets
│   ├── icons/                # Architecture diagram (SVG & PNG)
│   ├── mockups/              # Product hero and feature mockups
│   ├── SPEC.md               # Technical & product specification
│   ├── project-overview.md   # High-level subsystem summary
│   ├── DATASET_SOURCE_REGISTER.md
│   └── THIRD_PARTY_NOTICES.md
├── CHANGELOG.md
├── CONTRIBUTING.md
├── LICENSE
└── SECURITY.md
```

---

## Documentation

| Document | Purpose |
| :--- | :--- |
| [Product & Technical Spec](docs/SPEC.md) | Screen behavior, Room v10 tables, focus & backup rules |
| [Project Overview](docs/project-overview.md) | Concise subsystem breakdown across modules |
| [Syllabus Register](docs/DATASET_SOURCE_REGISTER.md) | Provenance for CBSE, JEE Main, and NEET templates |
| [Third-Party Notices](docs/THIRD_PARTY_NOTICES.md) | Licenses for bundled Space Mono, Phosphor icons, and SFX |
| [Changelog](CHANGELOG.md) | Version history and release highlights |
| [Security Policy](SECURITY.md) | Supported versions, vulnerability reporting, and verification |

---

## Troubleshooting

| Problem | Fix |
| :--- | :--- |
| Floating YouTube Pill does not start tracking | Grant both **Display over other apps** and **Notification access** in Settings → Calendars & Permissions |
| Today's calendar highlight differs after midnight | Kairo groups study logs by the `04:00` study-day boundary while Calendar highlights the civil date |
| Android reports a signature conflict | Back up your Kairo data before removing an installation signed with a different key. Then install the signed release APK. |
| Gradle fails looking for keystore | Copy your signing config into `release/keystore.properties` or set `ANDROID_KEYSTORE_*` environment variables |

---

## Contributing & License

Contributions are welcome via pull requests; see [CONTRIBUTING.md](CONTRIBUTING.md) and open issues labeled `good first issue`.

Released under the [MIT License](LICENSE) for application source code. Third-party fonts, icons, and bundled audio retain their respective terms noted in [docs/THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md).
