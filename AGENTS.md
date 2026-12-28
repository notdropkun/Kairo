# Kairo: agent instructions

Any coding agent working in this repository reads this file at the start of a session. It covers what this project is and the full procedure for publishing a release.

## What Kairo is

Kairo (internal package/folder: `Kairos`, application ID `dev.notdropkun.kairo`, Kotlin namespace `com.kairos.app`) is an offline-first native Android study workspace built with Kotlin, Jetpack Compose, Material 3, and Room SQLite v10. It declares zero accounts, zero cloud SDKs, and zero telemetry; the only network permission (`INTERNET`) is used solely for the user-initiated GitHub Releases in-app updater (`AppUpdater`, paired with `REQUEST_INSTALL_PACKAGES`).

Requires JDK 17 (Temurin), Android SDK Platform `37`, and Build Tools `36.0.0` / `37.0.0`.

## Ground rules

- Do not change app behavior, wording, or visuals unless the task asks for it. Keep edits scoped and report what changed.
- **Privacy & updater scope:** Never add telemetry, analytics, cloud SDKs, or embedded API keys. `INTERNET` and `REQUEST_INSTALL_PACKAGES` are used solely by the user-initiated `AppUpdater` (`https://api.github.com/repos/notdropkun/Kairo/releases/latest` — no browser fallback). `ELEVENLABS_API_KEY` stays empty (`""`).
- **App ID stability:** Keep `dev.notdropkun.kairo` (release) and `dev.notdropkun.kairo.review2` (debug via `applicationIdSuffix = ".review2"`). Leave the Kotlin namespace as `com.kairos.app`.
- **Four home-screen widgets:** `FocusStatsWidgetProvider` (`4x2`), `BentoWidgetProvider` (`Kairo Bento`), `CalendarWidgetProvider` (`4x4`), `QuickNormalFocusWidgetProvider` (`2x1`). Keep all four receivers `android:exported="true"` so launchers can discover and update them. Do not add, remove, or resize them without explicit approval.
- **Room DB v10 (`kairos_db`):** Historical schemas `app/schemas/com.kairos.app.data.local.KairosDatabase/1.json`..`10.json` are append-only. Any schema change requires a new version, exported schema JSON, and explicit non-destructive `Migration`. Never use `fallbackToDestructiveMigration()`.
- **Backup safety:** Keep `android:allowBackup="false"`. All export/import goes through `KairosBackupManager` (SAF `.kairos` ZIP v2, reads v1) with checksum verification and rollback.
- **GitHub Actions pinning:** Keep all `uses:` steps in `.github/workflows/*.yml` pinned to full 40-char commit SHAs.
- **Voice assets:** Kai's 228 offline voice clips live in `app/src/main/assets/voice/` (`Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice`, `Ryan`, Apache-2.0, 24 kHz mono OGG Opus, stored uncompressed via `noCompress += "ogg"`). Reproducible pipeline: `tools/voice/`.

## Build variants

Kairo has **no product flavors** — only two build types:

- `debug`: `dev.notdropkun.kairo.review2` (`:app:assembleDebug`) — never published
- `release`: `dev.notdropkun.kairo` (`:app:assembleRelease`) — the only shipped APK, with R8 minification and resource shrinking

## Testing

Run local checks with `--no-daemon`; full details and device-test commands are in `docs/testing.md`.

- Local unit/Robolectric/Compose tests: `.\gradlew.bat :app:testDebugUnitTest --no-daemon`
- Coverage: `.\gradlew.bat :app:jacocoTestReport --no-daemon`
- Compose Preview screenshot tests: `.\gradlew.bat :app:testDebugScreenshotTestDefaultTestSuite --no-daemon` (update goldens only for intentional visual changes via `:app:updateDebugScreenshotTestDefaultTestSuite`)
- Static checks: `.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon`
- Hilt tests replace `AppModule` with `TestAppModule` (local) or `InstrumentedTestAppModule` (device) using in-memory Room + isolated DataStore. Never point tests at real user data or a dedicated device's database.
- Instrumented tests require an emulator/device; keep Gradle builds separate from the emulator on the 7.7 GB host (build the APKs first, then install/run, or run `connectedDebugAndroidTest` only where RAM allows).

## "Publish this APK"

When the user says "publish this APK", "release this", "ship it", or similar, run this whole procedure end to end and report the result. Do not stop partway for confirmation unless a check fails.

### 1. Read the current state

- `app/build.gradle.kts`, `defaultConfig { versionCode, versionName }`: the single source of truth for the version.
- `gh release list -R notdropkun/Kairo`: the newest published tag.
- Top of `CHANGELOG.md`: the newest section.

Never reuse a version and never go backwards.

### 2. Bump the version

In `app/build.gradle.kts`, inside `defaultConfig`:

- `versionCode`: previous highest plus one (integer, never reused or lowered).
- `versionName`: semver string. Patch (`1.1.1`) for fixes/polish, minor (`1.2.0`) for new features, major (`2.0.0`) for redesigns.
- Git tag: `v` plus `versionName`, exactly (for example `v1.1.0`).

### 3. Write the changelog entry

Add a new section at the top of `CHANGELOG.md`, above the previous release:

```markdown
## [1.1.0] — YYYY-MM-DD
```

Use `### Added`, `### Changed`, `### Fixed`, and `### Security & Privacy` subsections as applicable. Match the existing bold lead-in style. This section becomes the release notes.

### 4. Update docs, commit, and push to `main`

Update `README.md` release badges/download commands to match the new version, then run unit tests + lint (`.\gradlew.bat :app:testDebugUnitTest :app:lintDebug --no-daemon`). Commit and push to `main` before publishing — the release tag must point to the exact commit that produced the APK. Never publish from a dirty tree.

### 5. Build the signed release APK

```powershell
.\gradlew.bat :app:assembleRelease --no-daemon
```

Output: `app\build\outputs\apk\release\app-release.apk`. Wait for `BUILD SUCCESSFUL`.

Signing lookup order in `app/build.gradle.kts`:

1. **Environment variables** (used in CI / `.github/workflows/release-apks.yml`):
   - `ANDROID_KEYSTORE_PATH` (CI secret: `ANDROID_KEYSTORE_BASE64`, decoded to a temp file)
   - `ANDROID_KEYSTORE_ALIAS`
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_PASSWORD`
2. **Local fallback** (git-ignored `release/` directory):
   - `release/keystore.properties` with keys: `storeFile`, `keyAlias`, `storePassword`, `keyPassword`
   - Keystore file: `release/kairos-release-key.jks` (`PKCS12`, alias `kairos_release`)

Note: `%USERPROFILE%\.gradle\gradle.properties` is **not** read by Kairo's `app/build.gradle.kts`. If neither the env vars nor `release/keystore.properties` are present, `signingConfigs.findByName("release")` is `null` and the build will **not** be signed with the release key. Never skip the certificate check in step 6.

### 6. Verify before uploading — all four checks must pass

Tools live in `%LOCALAPPDATA%\Android\Sdk\build-tools\36.0.0\` (or `37.0.0\`): `aapt2.exe` and `apksigner.bat`.

1. **Package, version, label, debuggable:**

```powershell
aapt2 dump badging app\build\outputs\apk\release\app-release.apk
```

Must show `package: name='dev.notdropkun.kairo'`, `versionCode='<new>'`, `versionName='<new>'`, `application-label:'Kairo'`, and **no** `application-debuggable`.

2. **Permissions (only expected updater + offline permissions):**

```powershell
aapt2 dump permissions app\build\outputs\apk\release\app-release.apk
```

Confirm only Kairo's expected permissions appear (`INTERNET` and `REQUEST_INSTALL_PACKAGES` strictly for the in-app updater, plus `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `SYSTEM_ALERT_WINDOW`, `READ_CALENDAR`, `WRITE_CALENDAR`, `VIBRATE`, `RECEIVE_BOOT_COMPLETED`).

3. **Signature:**

```powershell
apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
```

The signer certificate SHA-256 must be `9cf141b491b0f52d27333aa6c70be7bfa06af0772ef17c28b46e0810cc7861ff` (`CN=Kairos Study App, OU=Mobile, O=Kairos, C=IN`). Any other value — especially `CN=Android Debug` or unsigned — is a hard stop. Do not publish.

4. **Record exact byte size and SHA-256:**

```powershell
(Get-Item app\build\outputs\apk\release\app-release.apk).Length
(Get-FileHash app\build\outputs\apk\release\app-release.apk -Algorithm SHA256).Hash
```

If any check fails, fix it or report it. Never publish an APK that failed a check.

### 7. Stage the asset

Copy the APK outside tracked source (e.g., `release\Kairo-v<versionName>.apk` or a temp directory) named `Kairo-v<versionName>.apk` (matching `.github/workflows/release-apks.yml`).

### 8. Publish the release

```powershell
gh auth status                          # must be notdropkun
gh release view v<versionName>          # must fail: no release with this tag yet
gh release list -R notdropkun/Kairo     # no leftover draft holding this tag
```

Build the notes file from the new `CHANGELOG.md` section body, then append:

```markdown
**APK:** Kairo-v<versionName>.apk, <bytes> bytes
**SHA-256:** <hash>
```

Publish with `--latest`:

```powershell
gh release create v<versionName> .\release\Kairo-v<versionName>.apk --target main --title "Kairo v<versionName>" --notes-file .\notes-<versionName>.md --latest
```

### 9. Verify what GitHub is actually serving

```powershell
gh release view v<versionName> --json tagName,isDraft,isLatest,assets
curl.exe -sS -I -L https://github.com/notdropkun/Kairo/releases/download/v<versionName>/Kairo-v<versionName>.apk
curl.exe -sS -L -o served.apk https://github.com/notdropkun/Kairo/releases/download/v<versionName>/Kairo-v<versionName>.apk
(Get-FileHash served.apk -Algorithm SHA256).Hash
```

Expect `isDraft: false`, `isLatest: true`, HTTP `200`, matching `Content-Length`, and a SHA-256 identical to the local signed APK.

### Never

- Publish without passing all four verification checks (especially the signer certificate check).
- Generate a new keystore (breaks in-place updates for existing installs).
- Reuse or lower `versionCode`, or reuse a published `versionName`.
- Overwrite or delete an asset on a published release — ship a new patch version instead.
- Publish a debug build (`dev.notdropkun.kairo.review2`).
- Print, copy, or commit `release/kairos-release-key.jks`, `release/keystore.properties`, passwords, or `local.properties`.
- Touch historical `app/schemas/` JSON files (`1.json`..`10.json`) or `docs/mockups/`.


## Local machine details

Never commit local machine details. No absolute local paths (such as C:\Users\<name>\...), no Windows usernames, no machine names, in any file, commit message, README, example, screenshot or notebook. Use relative paths or a placeholder like <project-root>. Check the diff for these before every commit and remove any you find.
