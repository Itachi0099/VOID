# CLAUDE.md — VOID

Context for AI sessions working on this repo. Read this, then `PROGRESS.md`, then `git log -5`.

## What this is

Custom lightweight Android TV launcher (VOID) for one TCL 43S5K — debloat deferred indefinitely —
(Android TV OS 14, reportedly 1 GB RAM). Owner reviews phase handoffs with GPT (`HANDOFF.md`).

## Hard rules (owner's non-negotiables)

- Never: root, unlock bootloader, flash, touch system partitions, factory reset, touch DRM/Widevine,
  bypass ads/subscriptions in third-party apps, disable the stock launcher before a tested fallback exists.
- Never `pm uninstall` system packages; prefer `pm disable-user --user 0`, and only after owner approval.
- Ask before ANY change to TV packages or persistent settings, launcher replacement, or publishing.
- Read-only ADB investigation and local dev work: proceed without asking.
- No device identifiers (serial, MAC, IP, account names) in committed files. Raw dumps go in
  `reports/raw/` (git-ignored). Redact before copying anything into `docs/`.
- Never fabricate measurements. Label: measured / observed manually / estimated.
- A task is complete only after verification, not after implementation.

## Workflow

- `scripts/connect.sh` — pair/connect over Wi-Fi ADB. Target stored in `.device` (git-ignored).
- `scripts/audit.sh` — read-only dump into `reports/raw/<timestamp>/`.
- Every TV modification: record command + rollback in `RECOVERY.md` before running it.
- Commit verified source/doc changes locally; do not push without approval.

## Environment (verified 2026-12-17)

macOS 27.3 arm64, Homebrew, adb 37.0.3 (`/opt/homebrew/bin/adb`), git 2.54. JDK 17 (`openjdk@17`, keg-only),
Android SDK in `~/Library/Android/sdk` (platform 35, build-tools 35.0.0, emulator, `android-34;android-tv;arm64-v8a`).
No Android Studio. **Always `. scripts/env.sh` first** (sets JAVA_HOME/ANDROID_HOME for that shell only).

## VOID launcher

- Project: `launcher/` (wrapper Gradle 8.10.2, AGP 8.7.3, Kotlin 2.0.21). App ID `app.voidtv.launcher`.
- Verify: `cd launcher && ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`;
  emulator tests: start AVD `void_tv_720p`, then `ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest`.
- Gradle network can time out in the sandbox. Run gradlew outside the sandbox if dependency resolution hangs.
- When the emulator and the TV are both connected, always pass `-s` / `ANDROID_SERIAL`. Installs/updates on the TV need owner
  approval each time and **must use `adb install --user 0`** (the default installs for user 10 too).
- Release signing: `scripts/sign-release.sh` (owner types the key password; never store it). Key: `~/.android/void/`.
- Design tokens are in three places, which must stay in sync: `res/values/colors.xml`, `ui/design/Tokens.kt`, `DESIGN_SYSTEM.md`.
- Keep: zero permissions, no HOME filter (until approved), no network, no polling, RecyclerView as the only dependency.
