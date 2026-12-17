# CHANGELOG

## v0.1.0 — 2026-12-17 (built and verified locally + on emulator; NOT installed on the TV)
- Native Kotlin/Views launcher app `app.voidtv.launcher` in `launcher/` (AGP 8.7.3, Kotlin 2.0.21,
  min 26 / target 35). Only runtime dependency: `androidx.recyclerview:recyclerview:1.3.2`.
- Home: dot-matrix VOID wordmark + red square, input + settings controls, dot-matrix clock (system 12/24 h,
  minute-tick updates only) with muted date, favourites dock (installed defaults only) + All apps tile.
- App discovery via MAIN/LEANBACK_LAUNCHER, de-duplicated, alphabetical; live package add/remove updates.
- Monochrome artwork masks from banners/icons, bounded LRU cache, background decode, trim-memory aware.
- D-pad: LEFT/RIGHT in dock (no wrap-out), UP → top controls, DOWN → drawer, OK launches, BACK closes the
  drawer or exits to the stock launcher. Focus is restored after returning and across process recreation.
- Drawer: 6-column alphabetical grid with labels, inflated on first use.
- Manifest: zero permissions, one activity, no HOME category, backup disabled.
- Tests: 31 JVM unit tests, 5 instrumented D-pad navigation tests (emulator). Lint: no issues.

## Unreleased
- Phase 3A: read-only package evidence (`scripts/pkg_evidence.py`, `docs/package-analysis.md`).
- Standby/wake + reboot timing (`scripts/powerwatch.sh`).
- Active baseline: home idle, D-pad frame stats, app launch, return-home, switching (`benchmark.sh` modes).
- Phase 0 wireless ADB, Phase 1 read-only audit docs, passive baseline, HANDOFF #1.
- Project scaffold, documentation skeleton, connection and read-only audit scripts.
