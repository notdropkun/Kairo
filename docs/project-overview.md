# Kairo — Project Overview (`1.0.0`)

- **Project Name:** Kairo / Kairos (`dev.notdropkun.kairo`)
- **Platform:** Native Android APK (Kotlin + Jetpack Compose + Material 3 + Room SQLite v10, `minSdk 29` / `compileSdk 37` / `targetSdk 37`, offline-first with `INTERNET` removed)
- **Target Audience:** Students (CBSE Class X & XII, JEE Main, NEET UG, University & Self-Paced Learners)

## Core Modules
1. **Onboarding, Kai Companion & Offline Voice:**
   - Pure `#000000` living ASCII `"Hello / there."` greeting -> 4-part progressive mechanical Kai assembly -> Dawn awakening -> optional 7-stop Spotlight Guided Tour (replayable from Settings).
   - `KairoVoiceGuide` serves 228 bundled Apache-2.0 OGG Opus clips (`Qwen3-TTS-12Hz-1.7B-CustomVoice`, speaker `Ryan`) offline with non-repeat rotation, situational triggers, expression syncing, and amplitude reactivity alongside 8 bundled Sound Lab cues in `KairosSoundEngine`.
2. **Home Cockpit (`HomeScreen`):**
   - Dark Titanium Sapphire workspace, Timefold header, draggable dock, interactive Kai companion, nearest-exam countdown, 5-day selector strip, `Today's study plan` shortcut, dismissible `Continue studying` card, and daily rotating ASCII artwork.
3. **Focus, Floating YouTube Pill & Study Day Replay (`FocusScreen`, `HistoryScreen`):**
   - `0–120m` (expandable to `180m`) rotary dial with `−5 min` / `+5 min` detents, `Open Timer`, and **Hold 2s to Start**.
   - One-tap Floating YouTube Pill over YouTube/compatible clients with Paper-Solving Wait Mode, timestamp capture, JSON history export, and atomic per-session removal.
4. **Exams, Automatic Adaptive Plan & Chapter Libraries (`ExamsScreen`, `StudyPlanEngine`):**
   - Automatic missed-day adaptive `Today's Study Plan` + `Pending Tasks` queue, AI Syllabus & Date-Sheet Importer, verified `CBSE Class X / XII` + `JEE Main 2027` + `NEET 2026` baseline templates, 2-column layered folders, and 4-section Chapter Library (`Saved Lectures`, `Question Practice Logger`, `Mock Test Analysis`, SAF `Local Resources`).
5. **Calendar, Split Settings & Complete-State Backup (`CalendarScreen`, `SettingsOverlayV2`, `KairosBackupManager`):**
   - Google-Calendar-inspired Monday-first month grid with two-way `CalendarContract` sync, minute-precision `TimePickerDialog` study-day cutoff (`04:00` default), adaptive exam/inactivity reminders, Lanyard/Holo profile card, GitHub releases check, and full-state SAF Backup & Restore.
6. **Home Screen Widgets (`KairosWidgets`):**
   - **Focus (`4x2`)**, **Bento**, **Calendar (`4x4`)**, and **Quick Start (`2x1`)**.
