# VOID

A lightweight, ad-free home screen experience for Android TV, developed against a
TCL 43S5K (Android TV OS 14).

**Status:** VOID v0.2.0 is built and verified locally and on an Android TV emulator. **Not installed on the TV.**
The TV is unmodified apart from owner-enabled debugging. Debloating is deferred indefinitely.

![VOID home (emulator)](reports/screens/v0.1-home-emulator.png)

## Build

```sh
. scripts/env.sh          # JDK 17 + Android SDK for this shell
cd launcher
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Outputs: `launcher/app/build/outputs/apk/{debug,release}/`. Release signing reads `~/.android/void/keystore.properties`
(outside the repo). Without that file the release APK is left unsigned.

## Principles

- Reversible: every device change has a documented rollback in [RECOVERY.md](RECOVERY.md).
- Evidence first: no change without a measurement before and after.
- No root, no bootloader unlock, no custom firmware, no DRM changes.
- The launcher (later phases) is native Kotlin, no WebView, no telemetry, no network requirement.

## Layout

| Path | Purpose |
|---|---|
| `PROGRESS.md` | Source of truth for task status |
| `CLAUDE.md` | Context for AI sessions resuming the work |
| `DECISIONS.md` | Architecture/process decision log |
| `RECOVERY.md` | How to undo everything |
| `HANDOFF.md` | Phase-end report for external review |
| `ARCHITECTURE.md`, `DESIGN_SYSTEM.md` | How VOID is built and how it looks |
| `CHANGELOG.md`, `ROADMAP.md` | Releases and what comes later |
| `docs/` | Audit, baseline, feasibility and testing write-ups (redacted) |
| `scripts/` | `connect.sh`, `audit.sh` (read-only), later `benchmark.sh`, `restore.sh` |
| `reports/raw/` | Raw device dumps — **git-ignored**, may contain private identifiers |
| `backups/` | Package/settings snapshots — **git-ignored** |
| `launcher/` | VOID Android project (Gradle wrapper, `app/`, `tools/gen_dot_assets.py`) |
| `reports/screens/` | Emulator screenshots (no device data) |

## Not yet licensed / not published

Do not publish this repository until the owner approves and a license is chosen.
