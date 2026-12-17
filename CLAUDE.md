# CLAUDE.md — VOID

Context for AI sessions working on this repo. Read this, then `PROGRESS.md`, then `git log -5`.

## What this is

Custom lightweight Android TV launcher + careful, reversible debloat for one TCL 43S5K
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

macOS 27.3 arm64, Homebrew, adb 37.0.3 (`/opt/homebrew/bin/adb`), OpenJDK 25.0.2, git 2.54.
Not installed (not needed yet): Android SDK, Android Studio, Gradle, Kotlin. JDK 17/21 will likely
be needed for AGP when the launcher work begins — JDK 25 may be too new for current AGP.
