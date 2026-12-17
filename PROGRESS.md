# PROGRESS

Legend: `[x]` done and verified · `[~]` in progress · `[ ]` not started

Last verified device state: **unmodified** (no ADB connection yet).

## Phase 0 — Environment and connection

- [x] Inspect Mac environment (2026-12-17): brew, adb 37.0.3, fastboot, OpenJDK 25.0.2, git present;
      Android SDK / Studio / Gradle / Kotlin absent — not needed for Phase 0–3.
- [x] Create VOID repo, docs skeleton, `.gitignore` excluding private data.
- [x] `scripts/connect.sh` and read-only `scripts/audit.sh`.
- [ ] Enable Developer Options on TV (manual).
- [ ] Identify available debugging options on TCL firmware (USB debugging / Wireless debugging / network ADB).
- [ ] Enable the supported debugging method.
- [ ] Pair Mac with TV.
- [ ] Connect; confirm `adb devices -l` shows the TV as `device` (not `unauthorized`).
- [ ] Verify identity: `ro.product.model` = 43S5K (or the TCL internal codename), Android 14 / API 34.
- [ ] Verify stability (reconnect after TV standby; note whether pairing persists).
- [ ] Verify read-only shell access.

## Phase 1 — Read-only system audit

- [ ] Run `scripts/audit.sh`
- [ ] `docs/hardware-audit.md`
- [ ] `docs/system-audit.md`
- [ ] Package inventory (raw, for Phase 3)

## Phase 2 — Performance baseline

- [ ] `scripts/benchmark.sh`
- [ ] `docs/performance-baseline.md`

## Phase-end

- [ ] `HANDOFF.md` for GPT review
