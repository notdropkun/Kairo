# Kairo — Product & Technical Specification (`1.0.0`)

**Platform:** Native Android APK (Kotlin + Jetpack Compose + Material 3 + Room SQLite v10, `minSdk 29` / `compileSdk 37` / `targetSdk 37`)  
**Posture:** 100% offline-first (`android.permission.INTERNET` removed), zero runtime network calls, zero telemetry

---

## 1. Visual System & Invariants
- **Titanium Sapphire Palette:** `#101115` Graphite background, `#C3CBD5` Titanium, `#A5CAFF` Sapphire, `#C4A9FF` Amethyst, `#F0F2F5` Frost text, Timefold header, and draggable 4-tab dock (`Home`, `Focus`, `Exams`, `Calendar`).
- **Offline-First & Private:** All Room tables (`kairos_db` v10), DataStore preferences (`kairos_prefs`), local SAF attachment copies, 228 bundled open-model voice OGG Opus clips (`assets/voice/`), and 8 bundled SFX WAV cues (`res/raw/`) remain strictly on device unless exported manually via Android's document picker.
- **Database Integrity:** Non-destructive Room migrations across `1.json`..`10.json` without destructive fallback.

---

## 2. Onboarding, Guided Tour & Audio Runtime
- **Onboarding (`IntroScreen`, `KaiMechanicalCompanion`):**
  - Opening screen renders cached full-width ASCII glyphs (`Hello / there.`) and `Next`, morphing smoothly into name entry where each typed character progressively assembles the 4 mechanical parts of Kai.
  - Awakening plays `Dawn` SFX (`KAI_AWAKENING`) followed sequentially by awakening dialogue, optional Android permission setup, default focus duration selection, and optional **Take Kai's tour** or **Enter Kairo**.
- **Guided Tour (`KairoGuidedTourOverlay`):** 7 stops (`Focus Dial`, `Lecture Pill`, `Exams and Study Plan`, `Calendar`, `Chronograph`, `Settings`, `Home`) with spotlight scrim, mute toggle, Back/Skip, and Settings replay support.
- **Voice & SFX (`KairoVoiceGuide`, `KairosSoundEngine`):** 228 bundled 24 kHz mono OGG Opus clips (`Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice`, Apache-2.0, speaker `Ryan`) across `onboarding/`, `calm/`, `chill/`, `reactions/` (including 9 rare Easter-egg taps), and `situational/`, with non-repeat multi-take rotation, Physics-context guard on Chill lecture quips, per-line `KaiExpression` mapping, and manifest amplitude envelopes driving `KaiMechanicalCompanion`; 8 bundled React Bits Sound Lab WAV cues (`Felt`, `Notch`, `Crest`, `Summit`, `Drawer`, `Advance`, `Dawn`, `Lantern`; global tab navigation is silent).

---

## 3. Core Screens & Engines

### 3.1 Home (`HomeScreen`)
- Greeting hero + interactive Kai companion above the nearest upcoming exam countdown, five consecutive local date selectors, `Today's study plan` quick link into Exams, dismissible `Continue studying` continuity card (`×` persisted in preferences and restorable in Settings → Study Preferences), and daily rotating ASCII artwork.

### 3.2 Focus, YouTube Pill & Lecture Chronograph (`FocusScreen`, `HistoryScreen`)
- **Rotary Focus Dial (`0–120m`, expandable to `180m`):** Drag ring with rate-limited `Notch` haptics/SFX or tap blended `−5 min` / `+5 min` detents above `Open Timer` and **Hold 2s to Start**.
- **One-Tap Floating YouTube Pill:** Reads active `MediaSession` metadata (`NotificationListenerService`) across YouTube and compatible clients (`ReVanced`, `Morphe`, `RVX`, `Vanced`, `NewPipe`), tracks solving wait pauses, and captures timestamp bookmarks.
- **Lecture Chronograph / Study Day Replay (`HistoryScreen`):** Chronological sessions, 7-day recap, manual lecture attachment, JSON study history export, and confirmed per-session removal preserving saved notes and scheduled revisions.

### 3.3 Exams, Automatic Adaptive Plan & Chapter Library (`ExamsScreen`, `StudyPlanEngine`)
- **Automatic & Missed-Day Adaptive Study Plan:** Populates Today's Study Plan automatically from upcoming exams, incomplete chapters, rough confidence flags, and due spaced revisions; on new study days, calmly carries forward up to 2 unfinished missed tasks (skipping finished chapters or past exams) within the user's daily focus budget while preserving any manual edits, completions, or dismissals. Also includes inline `Pending Tasks`, manual `+ Add task`, and interactive `Study options` replanning with undo support.
- **Two-Column Folder Grid & Syllabi:** Supports CBSE Class X & XII (`2026–27`), JEE Main (`2027`), NEET UG (`2026` baseline), manual CRUD, archiving, and structured syllabus JSON/pipe import.
- **Four-Section Chapter Library:** Strictly ordered sections — `Saved Lectures`, `Question Practice Logger`, `Mock Test Analysis`, and SAF `Local Resources`.

### 3.4 Calendar & Adaptive Reminders (`CalendarScreen`, `ReminderScheduler`)
- **Google-Calendar-Style Month Grid:** Full-width Monday-first table with crisp row/column hairlines, overflow prev/next month days, continuous cross-week/cross-month event ribbons, civil-date Today pill, Study Stars, external calendar duplicate filtering, per-calendar & per-event priority overrides, two-way `CalendarContract` sync, and a 7-day Midnight-Safe study curve.
- **Notifications:** Grouped adaptive exam countdown alerts (`10d` >60d / `5d` 1–60d / exam day), optional revision reminders, and gentle 2-day inactivity check-ins.

### 3.5 Settings, Lanyard Card & Complete-State Backup (`SettingsOverlayV2`, `KairosBackupManager`)
- Split overlay with touch-physics Lanyard ID Card transitioning into full-screen touch-reactive Holo Card, theme/accent controls, Calm/Chill voice & SFX/haptic toggles, standard Android `TimePickerDialog` study-day reset (`04:00` default), in-app `Check for updates` link (`https://github.com/notdropkun/Kairo/releases/latest`), and format v2 (with v1 restore compatibility) SAF Complete-State Backup & Restore with rollback protection.

### 3.6 Home Screen Widgets (`KairosWidgets`)
- Four Android `AppWidgetProvider` components: **Focus** (`4x2`), **Bento** (`Kairo Bento`), **Calendar** (`4x4` with independent month navigation and continuous multi-day spans), and **Quick Start** (`2x1`).

---

## 4. Database Schema (Room v10)
Tables defined in `KairosDatabase` (`app/schemas/com.kairos.app.data.local.KairosDatabase/10.json`):
`exam_groups`, `subject_papers`, `syllabus_topics`, `focus_sessions`, `lecture_segments`, `lecture_notes`, `revision_blocks`, `study_plan_tasks`, `practice_logs`, `mock_test_records`, `local_resources`, and `calendar_event_meta`.
