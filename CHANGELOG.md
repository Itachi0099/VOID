# Changelog

## v0.8.0 · Atmosphere and Now Playing

**Release draft · 18 December 2026 · development builds only**

Open the music note on VOID Home to see the current Spotify track. Now Playing pairs the cover with a gradient sampled from the artwork, a dot-matrix clock and a progress bar. The remote reveals the controls Spotify makes available. Back returns to the dock.

Music shares one session reader across the player and lighting. Missing artwork falls back to a monogram. If playback transfers away, the screen stays open with a “Nothing playing” message. Standard keeps the standalone launcher and Cinema Mode without a notification listener.

### Revision history

| Local revision | Scope |
| --- | --- |
| `c2bbd8a` · v0.8.0 tag | Atmosphere, immersive Now Playing and shared playback. The checkpoint passed 378 tests. |
| `2cb183f` · Music r2 | STAGE widens and brightens the light around Now Playing. Home keeps its existing profile. |
| `b05128e` · r3 fix | Pausing freezes the glow and stops drift. Standard ignores stale notification access after an edition switch. |
| `ca38475` | Records the Music r3 installation on the physical TV. Documentation only. |

The existing tag excludes both refinements. The final release revision remains open. See [TV measurements](README.md#measurements) for r2 and the pending r3 check.

## v0.7.1 · Spotify integration

Standard and Music share one app ID. Music can use Android notification access to read Spotify’s active media session and derive Aura colours locally. A follow-up corrected artwork detection on the TV.

## v0.7.0 · Aura

Added on-screen edge lighting with Aura, Wave and Minimal styles, sample palettes, a preview and reduced motion. Live Spotify support arrived in the next milestone.

## v0.6.0 · Standalone launcher

Added Cinema Mode, quiet colour artwork, configurable dock layout and transparent, soft or solid tiles. Limited drawer prewarming to the first screen.

## v0.5.1 · Standalone cleanup

Removed the experimental Home alias and accessibility service. Added a disk cache for rendered artwork.

## v0.5.0 · Home experiment

Tested optional Home-button handling on the emulator. The experiment ended in v0.5.1.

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

## Early development tooling
- Phase 3A: read-only package evidence (`scripts/pkg_evidence.py`, `docs/package-analysis.md`).
- Standby/wake + reboot timing (`scripts/powerwatch.sh`).
- Active baseline: home idle, D-pad frame stats, app launch, return-home, switching (`benchmark.sh` modes).
- Phase 0 wireless ADB, Phase 1 read-only audit docs, passive baseline, HANDOFF #1.
- Project scaffold, documentation skeleton, connection and read-only audit scripts.
