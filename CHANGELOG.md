# Changelog

## v1.0.0 · Release candidate

- Home stops drawing behind the opaque app drawer. Aura now schedules frames against the display refresh clock.
- Music explains the optional Red shortcut and volume-key limitation before opening Android Accessibility settings.
- About lists optional access. Music source reports when Spotify is missing. Failed launches log only the target component.
- The navigation benchmark avoids force-stopping VOID while its Red service is enabled.

[Candidate measurements](docs/PERFORMANCE.md) · [Remote compatibility](README.md#red-in-other-apps)

## v0.8.1 · Frame synchronisation and remote shortcuts

- Progress and drift follow Aura frames. On the physical TV, two animated runs reached 14.2 fps at 19.6–27.4 MiB PSS. Average process CPU ticks fell by 22% against v0.8.0 r2.
- VOID drew zero background frames in 60 seconds and completed 25 minutes of continuous playback.
- All four configurable colour buttons worked inside VOID. Holding a key triggers one action.
- The Home navigation test recorded 14.6% janky frames. A matched-load investigation is pending.
- Standard passed 155 unit and 53 emulator tests. Music passed 156 unit and 86 emulator tests. Both lint checks passed.

[Physical measurements](docs/PERFORMANCE.md)

## v0.8.0 · Atmosphere and Now Playing

**18 December 2026**

Open the music note on VOID Home to see the current Spotify track. Now Playing pairs the cover with a gradient sampled from the artwork, a dot-matrix clock and a progress bar. The remote reveals the controls Spotify makes available. Back returns to the dock.

Music shares one session reader across the player and lighting. Missing artwork falls back to a monogram. If playback transfers away, the screen stays open with a “Nothing playing” message. Standard keeps the standalone launcher and Cinema Mode without a notification listener.

### Implementation and TV validation

- **STAGE Aura** (Now Playing only): brighter, deeper edge light with slow breathing, palette glows along the edges
  and a short flare on track change. Home Aura unchanged.
- **Paused = still** (r3): Now Playing animates only while genuinely playing; paused shows a still frame
  (TV, 60 s paused: frames 1086 → 1, VOID ticks 964 → 1, system CPU 14.1% → 7.4%, PSS 29.4 → 18.7 MiB).
- Standard edition never reports notification access (a stale approval entry can remain after switching editions).
- TV validation: controls, keep-screen-on paths, 10-min Ambient Mode and 20-min sleep thresholds all behave natively.
- **Atmosphere** (`ui/atmosphere`): `AtmosphereController` is the only owner of `FLAG_KEEP_SCREEN_ON`, decided by the
  pure `AtmospherePolicy` (explicit Now Playing entry + resumed + access + genuine Spotify PLAYING + animating visuals).
  Cinema moved into `CinemaScene` with behavioural parity.
- **Now Playing** (music edition only): note icon on Home appears while Spotify plays/pauses; full-screen
  `NowPlayingActivity` with large artwork, title/artist/album, progress with elapsed/remaining, only advertised transport
  buttons (auto-hide 4 s), dot-matrix clock, album gradient + Aura, cross-fade transitions, fallbacks; BACK returns
  Home; volume/media keys untouched. No wake locks, no DreamService, no settings changes.
- `PlaybackHub`: one shared Spotify session reader for Aura, Atmosphere and Now Playing. Artwork kept up to 320 px
  (Spotify 300×300 untouched), one bitmap held; revocation surfaces via `onStatusChanged`.
- At the original tag, standard 137 unit / 37 instrumented, music 138 / 66; lint clean. Release unsigned: standard 198,498 B
  (0 permissions, 0 services, no Now Playing), music 224,274 B (listener + NowPlayingActivity, 0 permissions).

## v0.7.1 · Spotify integration — 2026-12-18
- New-install Aura defaults: Wave, 15 fps, 60% intensity. Stored choices are kept.
- Two editions with the same app ID. **standard** (default): zero permissions, no services, no music provider.
  **music** (optional): declares only the notification-listener service, so VOID can read Spotify's MediaSession
  once the owner grants access on the TV. Settings › Aura › Music source shows "Not in this build" /
  "access off" (opens the system access page) / "connected".
- Aura renderer refactor: shared `AuraRenderer`; experimental `AuraSurfaceView` (debug-only switch
  `void.aura.renderer=canvas|surface|surface-half`). Default stays canvas (no measured TV gain yet).
- `scripts/bench-aura.sh fps-compare`; `scripts/sign-release.sh music`.
- TV trial fixes: album art via local links + privacy-safe Music source diagnostic; artwork identity by content
  fingerprint (palette was reset on every playback update, leaving the glow grey on the TV).
- Installed on the TV (music edition, owner-approved); Spotify trial passed 12/12 (docs/PERFORMANCE.md, PROGRESS.md).
- Tests: standard 82 unit / 27 instrumented, music 83 / 28 (incl. a real MediaSession round-trip on the emulator);
  lint clean. Release unsigned: standard 196,010 B, music 202,006 B.

## v0.7.0 · Aura — 2026-12-17
- Aura (default off): ambient edge light on VOID's own screen only — Aura, Wave, Minimal; intensity, speed, colours
  (from album or 6 sample palettes), reduced motion; labelled preview with sample colours (BACK ends it).
- Settings › Aura. Nothing is created for Aura while it is off (no view, no provider, no callbacks).
- Spotify playback provider (MediaSession) included but inactive: needs notification access, which is not declared in
  the manifest . Music mode therefore never activates in this build. Mock provider for development.
- Still zero permissions, no new dependencies, no network. 78 unit / 20 instrumented tests; lint clean; release
  200,502 B unsigned.

## v0.6.0 · Standalone launcher — 2026-12-17
- Transparent tiles by default (8% hairline), plus Soft and Solid. Dock size, app-name visibility, position and red
  accent are configurable (Settings › Appearance).
- Matrix clock: 8% ghost dots for unlit cells.
- Artwork: optical sizing with coverage weighting (larger symbols); per-package overrides; Play Store facets instead
  of a solid triangle. Render-versioned cache (old caches deleted).
- Quiet colour mode. Cinema mode (default off).
- Drawer prewarm limited to its first screen.
- 50 unit / 14 instrumented tests pass (36 dock layouts checked); lint clean; release 185,158 B unsigned.

## v0.5.1 — 2026-12-17
- Removed experimental HOME alias, accessibility Home-button service and their settings (kept in tag
  `experimental/home-integration-v0.5.0`).
- Artwork disk cache: cold starts load rendered art (≈1–2 ms/tile) instead of re-rendering (≈13–34 ms, emulator).
- 37 unit / 11 instrumented tests pass; lint clean; release 176,174 B unsigned.

## v0.5.0 — 2026-12-17 (emulator only; NOT installed on the TV)
- Optional "VOID Home button" accessibility service: short Home opens VOID, long Home opens Google TV. Key filtering
  only, separate `:homekey` process, debounce, ack with a 4 s fallback to Google TV, Pause switch in VOID.
- VOID settings: Home button page (status, pause, open Android accessibility settings).
- 43 unit / 9 instrumented tests pass; lint clean; release 179,826 B unsigned.

## v0.4.0 — 2026-12-17 (`8d0b3cc`; installed on TV; HOME replacement tested and rejected on this firmware)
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
- Phase 3A: read-only package evidence (`scripts/pkg_evidence.py`, `docs/ARCHITECTURE.md` §6.4).
- Standby/wake + reboot timing (`scripts/powerwatch.sh`).
- Active baseline: home idle, D-pad frame stats, app launch, return-home, switching (`benchmark.sh` modes).
- Phase 0 wireless ADB, Phase 1 read-only audit docs, passive baseline, first GPT handoff.
- Project scaffold, documentation skeleton, connection and read-only audit scripts.
