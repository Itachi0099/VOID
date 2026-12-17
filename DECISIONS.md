# DECISIONS

## D-001 — Use Homebrew's existing adb, defer the full Android SDK (2026-12-17)

**Context:** Phase 0–3 need only `adb`. adb 37.0.3 is already installed via Homebrew.
**Decision:** No SDK / Android Studio / Gradle install until Phase 4 (launcher PoC).
**Consequence:** Phase 4 will need a JDK supported by the Android Gradle Plugin (likely 17 or 21;
the installed JDK 25 may be unsupported) plus SDK command-line tools.

## D-002 — Raw dumps never committed (2026-12-17)

**Context:** `getprop`, `dumpsys` and package lists contain serials, MACs, account names and IPs.
**Decision:** Raw output lives in `reports/raw/` (git-ignored); only hand-redacted summaries go into `docs/`.

## D-003 — Reversible disabling only (2026-12-17)

**Decision:** Package changes (Phase 3) use `pm disable-user --user 0`, never `pm uninstall`
(even `--user 0`), so `pm enable` always restores. Storage gains are only claimed when `df` shows them.
