# VOID

A lightweight, ad-free home screen experience for Android TV, developed against a
TCL 43S5K (Android TV OS 14).

**Status:** Phase 0 — environment and ADB connection. Nothing on the TV has been modified.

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
| `docs/` | Audit, baseline and feasibility write-ups (redacted) |
| `scripts/` | `connect.sh`, `audit.sh` (read-only), later `benchmark.sh`, `restore.sh` |
| `reports/raw/` | Raw device dumps — **git-ignored**, may contain private identifiers |
| `backups/` | Package/settings snapshots — **git-ignored** |
| `launcher/` | Android project (Phase 4+) |

## Not yet licensed / not published

Do not publish this repository until the owner approves and a license is chosen.
