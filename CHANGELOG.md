# CHANGELOG

## v0.4.0 — 2026-12-17 (`8d0b3cc`; installed on TV)
- Default library: YouTube, Spotify, Netflix, Prime Video, JioHotstar, Play Store; other apps hidden in VOID only
  (one-time migration keeps user choices). 37 unit / 9 instrumented tests pass.

## v0.3.0 — 2026-12-17 (`5464b3e`; unit + emulator verified; NOT yet installed on the TV)
- HOME-capable `activity-alias` (`.HomeAlias`), **disabled by default**; VOID settings → Home screen (offer as Home,
  system chooser, open Google TV home). A Home intent while running returns to the dock.
- App discovery on a background thread + on-disk label cache; drawer prewarmed when idle; drawer resets when VOID is left.
- Monochrome symbols (themed icon → adaptive foreground → legacy icon) with optical sizing; banner fallback; gradient
  masks rejected; plate symbols keep their interior; monogram fallback (no duplicated names).
- Dock defaults: YouTube, Spotify, Netflix, Prime Video, JioHotstar. Vendor utilities hidden by default (VOID prefs only).
- Fix: first run without cached list put initial focus on Settings.
- 36 unit / 9 instrumented tests pass; lint clean; release 174 KB unsigned.

## v0.2.0 — 2026-12-17 (built and verified locally + on emulator; NOT installed on the TV)
- Context menu on long-press OK (or MENU): Move, Add/Remove favourite, Hide from VOID, App info;
  "VOID settings" on the All apps tile. Focus trapped in the menu; BACK returns focus to the tile.
- Dock reorder mode: LEFT/RIGHT carry the tile (held keys repeat), OK/UP/DOWN/BACK finish; persisted.
- VOID Settings: favourites and order (move earlier/later, remove, add), hidden apps (restore),
  artwork monochrome/original, clock format system/12 h/24 h, show clock, show date, animation
  standard/subtle, reduced motion (also follows the system animator setting), Android settings,
  reset VOID preferences (with confirmation), About. The gear opens VOID settings.
- Hiding affects VOID only — never disables or uninstalls anything. Hidden favourites keep their place.
- Focus polish: colour leads scale (120 ms vs 140 ms); menu in 150 ms / out 120 ms; settings rows fade 120 ms.
- Tests: 33 JVM unit tests; 9 instrumented tests (navigation, menu trap, long-press, reorder+persist,
  recreation). Lint: no issues. Release APK 168 KB.

## v0.1.0 — 2026-12-17 (built and verified locally + on emulator; NOT installed on the TV)
- Native Kotlin/Views launcher app `app.voidtv.launcher` in `launcher/` (AGP 8.7.3, Kotlin 2.0.21,
  min 26 / target 35). Only runtime dependency: `androidx.recyclerview:recyclerview:1.3.2`.
- Home: dot-matrix VOID wordmark + red square, input + settings controls, dot-matrix clock (system 12/24 h,
  minute-tick updates only) with muted date, favourites dock (installed defaults only) + All apps tile.
- App discovery via MAIN/LEANBACK_LAUNCHER, de-duplicated, alphabetical; live package add/remove updates.
- Monochrome artwork masks from banners/icons, bounded LRU cache, background decode, trim-memory aware.
- D-pad: LEFT/RIGHT in dock (no wrap-out), UP → top controls, DOWN → drawer, OK launches, BACK closes the
  drawer or exits to the stock launcher. Focus is restored after returning and across process recreation
  (process-death restore verified on the emulator during v0.2.0 testing).
- Drawer: 6-column alphabetical grid with labels, inflated on first use.
- Manifest: zero permissions, one activity, no HOME category, backup disabled.
- Tests: 31 JVM unit tests, 5 instrumented D-pad navigation tests (emulator). Lint: no issues.

## Unreleased
- Phase 3A: read-only package evidence (`scripts/pkg_evidence.py`, `docs/package-analysis.md`).
- Standby/wake + reboot timing (`scripts/powerwatch.sh`).
- Active baseline: home idle, D-pad frame stats, app launch, return-home, switching (`benchmark.sh` modes).
- Phase 0 wireless ADB, Phase 1 read-only audit docs, passive baseline, HANDOFF #1.
- Project scaffold, documentation skeleton, connection and read-only audit scripts.
