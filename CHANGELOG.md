# Changelog

All notable releases of **Kairo** are documented here.

## [1.1.0] — 2026-12-26

### Added
- **228-clip open-model Kai voice library:** Replaced all legacy ElevenLabs MP3 recordings with 228 expressive 24 kHz mono OGG Opus clips (`4.49 MB` total, `15.9 min` audio) generated with `Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice` (`Ryan`, Apache-2.0) across six emotion registers (`onboarding`, `calm`, `chill`, `reactions`, and `situational`).
- **Non-repeat rotation, rare taps & situational lines:** Added multi-take non-repeat selection across all 14 events in both `CALM` and `CHILL` packs, 9 rare Easter-egg tap reactions (`WINK`, `SARCASTIC`, `CELEBRATING`), and time-of-day/contextual cues (`LATE_NIGHT`, `MORNING_FRESH`, `EXAM_TOMORROW`, `STREAK_MILESTONE`, `MISSED_DAY_RETURN`, `LONG_SESSION_BREAK`).
- **Amplitude-reactive Kai companion:** Manifest speech envelopes (80 ms frames) drive live eye and visor pulse animations when Kai speaks.
- **Reproducible voice pipeline:** Added `tools/voice/` (`dialogue_kai.json`, `generate_kai_voices.py`, `Kairo_Kai_Voice_Colab.ipynb`, `README.md`) for reproducible GPU rendering, local mastering, and SHA-256 verification.

### Changed
- **Offline voice cleanup:** Removed legacy `ElevenLabsVoicePreset` / `DEFAULT_ELEVENLABS_VOICE_ID` / `setElevenLabsConfig` code and stored `.ogg` assets uncompressed (`noCompress += "ogg"`) for direct `MediaPlayer` asset playback.
- **Performance & polish:** Adopted `collectAsStateWithLifecycle` in `MainActivity`, memoized Calendar/Focus derivations, added `imePadding` / scroll ordering fixes across sheets and dialogs, added `contentType` to History rows, downsampled lecture thumbnails, and optimized Settings glass overlay rendering.
- **Release runbook & CI:** Added `AGENTS.md` release runbook, fixed the `CHANGELOG.md` URL in `release-apks.yml`, and added debug packaging checks to CI.

### Fixed
- **Backup widget prefs mismatch:** Fixed `KairosBackupManager` to back up and restore `CalendarWidgetProvider`'s actual `kairos_cal_widget` preferences instead of an unused pref name, plus canonical path and `relativePath` validation on restore.
- **Permission revocation & service safety:** Added `SecurityException` and `ForegroundServiceStartNotAllowedException` guards across `FocusTimerService`, `KairosReminderScheduler` (with `ACTION_DAILY_CHECK` allowlist), and `SystemCalendarRepository`.
- **Overlay insets & manifest hardening:** Clamped floating overlay dragging to system bar/cutout insets and explicitly declared `android.permission.INTERNET` removal via `tools:node="remove"` while keeping all four widget receivers exported for launcher discovery.

## [1.0.0] — 2026-12-23

### Highlights
- **Onboarding & Companion:** Living ASCII opener, progressive 4-part mechanical Kai assembly, Dawn audio cue, and interactive 7-stop Guided Tour with Settings replay.
- **Focus & Floating Lecture Pill:** `0–120m` (expandable to `180m`) rotary chronograph with blended `−5 min` / `+5 min` detents, 2s Hold-to-Start, YouTube `MediaSession` telemetry, Paper-Solving Wait Mode, bookmarks, and Lecture Chronograph (`Study Day Replay`) with JSON export and per-session deletion.
- **Exams & Auto-Adaptive Planner:** Verified CBSE Class X / XII (`2026–27`), JEE Main (`2027`), and NEET (`2026` baseline) templates, PDF/AI syllabus importer, automatic missed-day task adaptation, inline Pending Tasks queue, and 4-section chapter libraries (Saved Lectures, Question Practice Logger, Mock Test Analysis, Local Resources).
- **Google-Calendar-Style Grid & Widgets:** Continuous multi-week/cross-month ribbons, overflow boundary dates, duplicate external event filtering, Midnight-Safe (`04:00` default) 7-day curve, and 4 launcher widgets (`Focus`, `Bento`, `Calendar`, `Quick Start`).
- **Complete Backup & Privacy:** `android.permission.INTERNET` removed, Split Settings with interactive Lanyard/Holo ID card, GitHub Releases update link, and atomic SAF Backup & Restore with rollback safety.
