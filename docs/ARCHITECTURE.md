# ARCHITECTURE

Single reference for VOID's structure, architectural decisions (ADRs), design tokens, device facts and the Aura design.
Labels used throughout: **measured** (command output / instrumented), **observed manually**, **estimated**,
**documented** (Android docs / AOSP, not verified on this TV), **unverified**.

## v1.0.0 candidate

Home hides its drawing layer and stops Aura while the opaque drawer covers it. AuraPacer anchors rendering to vsync. Music includes an optional Accessibility service for the Red shortcut. It filters key events only after the user enables it, ignores non-Red keys and cannot read window content. Standard declares no services.

## v0.8.1 changes

The Now Playing view updates progress and drift on Aura frames during animation. Paused and reduced-motion states use a static ticker. Home, Settings and Now Playing share the foreground `RemoteKeys` dispatcher. `ColorKeyShortcuts` resolves each assignment and suppresses repeat actions. The original v0.8.1 checkpoint predates global Red.

## Contents
1. [Architecture and components](#1-architecture-and-components)
2. [Architectural decision records](#2-architectural-decision-records)
3. [Design system (tokens)](#3-design-system-tokens)
4. [v0.6.0 design decisions (current)](#4-v060-design-decisions-current)
5. [Aura v0.7.0 architecture](#5-aura-v070-architecture)
6. [Device facts and constraints](#6-device-facts-and-constraints)
7. [Closed investigations (conclusions)](#7-closed-investigations-conclusions)

## 1. Architecture and components

VOID is a single-module Android app (`launcher/app`, package `app.voidtv.launcher`) written in Kotlin with Android
Views. Its one runtime library is RecyclerView. It has no services, no receivers in the manifest, no network, no DI framework,
no Compose and no WebView. (The v0.7.0 `VoidNotificationListener` class exists in source but is **not declared in the
manifest**; see section 5.)

```
app.voidtv.launcher
├── VoidApp                 process singletons (lazy): prefs, apps, artwork; forwards onTrimMemory
├── core/                   pure Kotlin, JVM-unit-tested, no Android imports
│   ├── AppEntry, AppCatalog    de-duplicate, sort (Collator), filter hidden
│   ├── Favorites               defaults, displayed list, add/remove/move/merge
│   ├── VoidSettings            settings model + PreferenceRepository over a KeyValueStore
│   ├── ClockText               12/24 h formatting
│   ├── DotMatrixFont           5×7 glyph data
│   ├── MonoMask                logo/background separation → alpha mask
│   ├── Artwork                 OpticalSize, ArtOverrides, ArtKey (RENDER_VERSION)
│   ├── aura/                   AuraModel, AuraPolicy, AuraPalettes, AuraMath
│   └── media/                  Playback (state/info/provider interface), MockPlaybackProvider, PaletteExtractor
├── data/                   Android-backed implementations
│   ├── AppRepository           LEANBACK_LAUNCHER query, cache, package broadcasts (registered only while observed)
│   └── SharedPrefsStore        SharedPreferences "void_prefs" (apply(), backup excluded)
├── platform/Platform       every outgoing intent: launch app, Android settings, app info, inputs
│   └── media/                  MediaSessionPlaybackProvider, VoidNotificationListener (not in manifest)
└── ui/
    ├── design/Tokens           colours, motion policy
    ├── dot/DotMatrixView       dot-matrix text view
    ├── icons/LineIconView      gear / input / grid line icons, focus disc
    ├── art/ArtworkCache, ArtDiskCache   single background thread, LruCache (3 MB low-RAM / 8 MB), in-flight de-dup;
    │                                    disk cache of rendered art (deflated pixels, keyed by lastUpdateTime, 4 MiB cap)
    ├── tile/                   TileCardView (drawing), FocusAnimator, TileAdapter/TileHolder (dock + drawer)
    ├── home/                   HomeActivity (screen + key routing), ClockController, AuraController, AuraFactory
    ├── aura/                   AuraView/Layer/Geometry/Clock (renderer)
    ├── drawer/DrawerController all-apps grid layer (ViewStub, inflated on first use)
    ├── menu/MenuController     modal context menu layer (ViewStub)
    └── settings/               SettingsActivity (page stack), RowAdapter
```

### Runtime behaviour
- **One activity for the main experience.** The drawer and menu are layers in HomeActivity, so opening them starts no
  activity. Settings is a separate, non-exported activity. HomeActivity is `singleTask`, MAIN + LEANBACK_LAUNCHER only.
- **Nothing polls.** The clock re-renders on `ACTION_TIME_TICK` (once a minute) and on time, zone or locale changes.
  Those receivers are registered only between onStart and onStop. The package receiver is registered only while a
  screen is observing. Preferences are re-read on resume only when `revision` changed.
- **Artwork** is decoded off the main thread at tile size and cached as `ALPHA_8` masks (1 byte per pixel), or ARGB for
  Original. The cache drops to a quarter when the UI is hidden and empties on `TRIM_MEMORY_BACKGROUND`. Rendered art
  persists across process death on disk (cold start loads ≈1–2 ms/tile instead of re-rendering ≈13–34 ms, emulator).
- **Focus state** (dock index, drawer open + index) is saved in `onSaveInstanceState`, so it survives process death.
- **Key routing** (`HomeActivity.dispatchKeyEvent`), in priority order: BACK (menu → move mode → drawer → exit/stay),
  the open menu (focus trap), move mode, MENU (context menu), then the dock rules (UP/DOWN/edges). Everything else
  uses standard focus search. VOID intercepts no system keys.
- **Manifest/permissions:** zero permissions, `uses-feature` leanback and touchscreen `required=false`, `allowBackup=false` plus
  data-extraction rules excluding everything. No HOME category (see ADR-008/ADR-014).
- **Dependencies:** `androidx.recyclerview:recyclerview:1.3.2` (+ transitive androidx core/collection/customview/lifecycle-runtime)
  and the Kotlin stdlib. Test-only: junit, androidx.test. No native code, so it runs on the TV's 32-bit userspace.
- **Preferences** use new keys per feature (e.g. `aura*.v1`, `tile_style.v1`), so older stores read unchanged.

### What VOID never does
It doesn't disable, uninstall or hide apps at the system level ("hide" is a VOID preference), change system settings,
open network connections, or collect analytics.

## 2. Architectural decision records

All dates 2026-12-17 unless stated. Status: Accepted / Superseded / Rejected / Closed.

| ID | Decision | Status |
|---|---|---|
| ADR-001 | Homebrew `adb` only; defer the SDK | Superseded by ADR-004 |
| ADR-002 | Raw dumps never committed | Accepted |
| ADR-003 | Reversible disabling only (`pm disable-user --user 0`) | Accepted |
| ADR-004 | Android toolchain installed per user, no global config | Accepted |
| ADR-005 | Kotlin + Views + RecyclerView; no Compose | Accepted |
| ADR-006 | Application ID `app.voidtv.launcher` | Accepted |
| ADR-007 | Dot matrix drawn in code, not a font | Accepted |
| ADR-008 | First install is an ordinary app; HOME is a separate step | Superseded by ADR-014 (HOME closed) |
| ADR-009 | Inputs button opens the TV app, not a passthrough URI | Accepted |
| ADR-010 | "Hide" is a VOID preference only | Accepted |
| ADR-011 | Debloat deferred indefinitely | Accepted |
| ADR-012 | HOME replacement via role/disable launcherx rejected | Rejected |
| ADR-013 | Accessibility Home-key service (option C) tried, not shippable | Closed |
| ADR-014 | Product direction: VOID stays standalone | Accepted |
| ADR-015 | Aura inside VOID only; default off; no notification-listener declaration until owner decides | Accepted |
| ADR-016 | v0.6.0 visual direction (transparent tiles, optical sizing, cinema mode) | Accepted |

(IDs ADR-001…011 were previously D-001…D-011; the previous "ADR-002 (HOME access)" and "ADR-003 (product direction)"
are now ADR-012/013 and ADR-014.)

**ADR-001 — Use Homebrew's adb, defer the full Android SDK.** Phase 0–3 need only `adb` (37.0.3). No SDK/Studio/Gradle
until the launcher PoC; the JDK installed (25) is newer than AGP supports. *Superseded by ADR-004.*

**ADR-002 — Raw dumps never committed.** `getprop`, `dumpsys` and package lists contain serials, MACs, account names and
IPs. Raw output lives in `reports/raw/` (git-ignored); only hand-redacted summaries go into `docs/`.

**ADR-003 — Reversible disabling only.** Package changes use `pm disable-user --user 0`, never `pm uninstall` (even `--user 0`),
so `pm enable` always restores. Storage gains are only claimed when `df` shows them (disabling frees none: measured).

**ADR-004 — Android toolchain, per user, no global config.** JDK 17 (`brew openjdk@17`, keg-only), Android cmdline-tools + SDK in
`~/Library/Android/sdk` (platform 35, build-tools 35.0.0, emulator, one Android TV 14 image). Gradle via the checked-in wrapper
(8.10.2, SHA-256 pinned). `scripts/env.sh` sets JAVA_HOME/ANDROID_HOME for one shell only. No Android Studio. Why: AGP 8.7 needs
JDK 17+, and JDK 25 is newer than this AGP supports. Note: the wrapper download timed out through Java (curl worked), so the
distribution was fetched with curl, checked against Gradle's published SHA-256 and placed in the wrapper cache.

**ADR-005 — Kotlin + Android Views + RecyclerView; no Compose.** 32-bit, 932 MiB, `low_ram` device; the stock launcher uses
about 79 MiB PSS. Compose would add runtime/APK weight and JIT warm-up on a 4×A55 for no benefit. Result: release APK ≈ 168–200 KB.

**ADR-006 — Application ID `app.voidtv.launcher`.** `void` is a Java keyword so it can't be a package segment; the ID is
independent of any domain the owner may later use.

**ADR-007 — Dot matrix drawn in code.** Original 5×7 glyph table plus one `drawPoints` call per view: no font file, licence
or download; resolution independent. Body text uses the system sans-serif.

**ADR-008 — First install is an ordinary app.** v0.x declares only `LEANBACK_LAUNCHER`; HOME, chooser and recovery drills were
to come later with owner approval; the physical Home key is never intercepted. (HOME was later tried and closed: ADR-012–014.)

**ADR-009 — Inputs button opens the TV app.** Evidence: the `TvContract` passthrough VIEW intent resolves only to TCL's
browser. VOID opens the TV-input app's leanback launch intent (tvcenter → Live Channels → AOSP) and hides the button if none.

**ADR-010 — "Hide" is a VOID preference only.** Removes an app from VOID's dock/drawer. Never calls `pm`. Restored in VOID
settings → Hidden apps. Reset clears only `void_prefs`.

**ADR-011 — Debloat deferred indefinitely (owner).** The package classification stays a draft (section 6.4). The protected
list includes com.tcl.ttvs, com.tcl.partnercustomizer, Google Assistant and anything for OTA, DRM, streaming, BT, Wi-Fi, HDMI,
Cast or the remote. Only 4 GREEN packages were ever disabled (see `RECOVERY.md`). No further system-level debloating.

**ADR-012 — HOME replacement: options and outcome.** Measured context: launcherx's HOME filter has priority 2; setupwraith
`RecoveryActivity` has priority 1; VOID can't exceed 0. Selecting VOID in the HOME role is recorded but the Home key still
resolves to launcherx.

| # | Approach | Outcome |
|---|---|---|
| A | Role / Home chooser only | Not effective (measured) |
| B | Disable launcherx (+ setupwraith) | **Rejected permanently**: crashed system_server twice (`RECOVERY.md` incident) |
| C | AccessibilityService Home override (Projectivy model) | Prototyped, TV-trialled, not shippable (ADR-013) |
| D | Start VOID at boot (BOOT_COMPLETED) | Weak: background-start rules; gives boot only. Deferred, only useful with C |
| E | Vendor remote-key remapping | None found |
| F | Stay standalone | **Chosen** |

**ADR-013 — Accessibility Home-key service (option C).** v0.5.0 emulator prototype and one owner-present TV trial.
Design: `HomeKeyGate` (pure, 6 tests) + `HomeKeyService` in its own `:homekey` process, key filtering only
(`canRequestFilterKeyEvents`, no window content, no event types), explicit MAIN intent (not CATEGORY_HOME, which would make
VOID the system home process), 4 s ack fallback to Google TV, pause switch. Results: Home reaches the service on the real
remote (measured); warm open 8–433 ms, cold up to 2.45 s after streaming (target 500 ms); recovery drill passed; **holding
volume stops repeating while the service is on** (D-pad hold unaffected; restored on switch-off; owner-measured); long-press
Home was never detected (service consumed the down event so no repeats arrive). Likely cause of the volume regression:
Android's `KeyboardInterceptor` input-filter stage treats VOLUME keys specially (**S**, source-based hypothesis; the TCL policy
code can't be read without root) - inherent to any key-filtering accessibility service, so VOID code can't fix it.
Consent text on the TV: "can collect all of the text you type, except passwords". Service memory on emulator 16–18 MiB PSS, 0
CPU ticks/60 s; not measured on the TV. A time-based long-press (key-up `eventTime − downTime ≥ 500 ms`) was assessed as
feasible but doesn't fix volume. Option C2 (no key filtering; observe launcherx window changes) was not pursued. Code removed
from production in v0.5.1; preserved in tag `experimental/home-integration-v0.5.0` (`be35010`).

**ADR-014 — Product direction (owner + GPT) and final decision: VOID stays standalone.** Google TV remains the system HOME;
VOID is opened from the apps row. No accessibility interception; C2 not pursued; no further system-level debloating. Roadmap
that followed: v0.5.1 stabilisation → v0.6.0 design → v0.7.0 Aura.

**ADR-015 — Aura (v0.7.0).** Ambient lighting drawn only inside VOID's own activity: no overlay, no `SYSTEM_ALERT_WINDOW`, no
window outside VOID. Default off; "off means off" (no view, provider, callbacks or memory). Zero permissions, no new
dependencies, no network, no polling, no accessibility. Live Spotify metadata needs an enabled NotificationListenerService
(special access), so the listener is **not declared in the manifest** until the owner decides. Details in section 5.

**ADR-016 — v0.6.0 design.** Approved with changes; see section 4.

## 3. Design system (tokens)

About 95% monochrome, with one red accent. Built for a 43" 1080p panel whose UI renders at **1280×720 px, 213 dpi =
960×540 dp** (measured). Implemented in `res/values/{colors,dimens}.xml` and `ui/design/Tokens.kt`; **this section, `colors.xml`
and `Tokens.kt` are the three places the tokens live and must stay in sync.**

### Colour

| Token | Value | Use |
|---|---|---|
| `void_bg` | `#080808` | window and drawer background |
| `void_surface` | `#111111` | menu panel |
| `void_tile` | `#1B1B1D` | Solid tile at rest, panel stroke |
| `void_tile_focused` | `#F5F5F5` | focused tile / row / button disc |
| `void_text` | `#F5F5F5` | primary text, clock, wordmark, monochrome logos at rest |
| `void_text_secondary` | `#969696` | date, AM/PM, values, unfocused drawer labels |
| `void_on_focused` | `#080808` | logos and text on a focused surface |
| `void_accent` | `#FF3B30` | wordmark square, reorder mark, hidden-app mark. Nothing else. "Red accent: Off" uses `void_text` instead |
| `void_tile_outline` | `#14FFFFFF` (8% white) | Transparent tile hairline (1 dp), fades out on focus |
| `void_tile_soft` | `#0AFFFFFF` (4% white) | Soft tile fill at rest |
| `void_dot_ghost` | `#14FFFFFF` (8% white) | unlit clock dots ("Matrix" clock) |
| `void_symbol_rest` | `#C7FFFFFF` (78% white) | monochrome symbols, All apps grid and monograms at rest |

Android colours are `#AARRGGBB`; in Kotlin the same values are `0x14FFFFFF` etc. (`Tokens.kt`). The v0.6.0 proposal wrote
the alpha values as `#FFFFFF14`; that was wrong. A 12% white (`#1FFFFFFF`) was proposed for ghost dots and is not used:
the approved ghost opacity is 8%.

Monochrome artwork: VOID turns each app's banner (or icon) into an alpha mask by separating the logo from its
background (`core/MonoMask.kt`). Off-white at rest, near-black when focused. Art that can't be separated cleanly
(coverage < 2% or > 80%) falls back to the app name in text; gradient-like masks are rejected; plate symbols keep their
interior; monogram fallback (no duplicated names). Artwork modes: **Monochrome** (default), **Quiet colour**
(original art, 85% desaturated at rest, full colour on focus) and **Original colour**.

Optical sizing (`core/Artwork.kt`, `OpticalSize`): symbols are cropped to their ink, then scaled so sqrt(ink-box area)
≈ 62% of the art box height, weighted by ink coverage (light marks up to ×1.15, heavy marks down to ×0.90), and clamped
to 70% of the box height and 86% of its width. Per-package overrides (`ArtOverrides`) choose the source (icon or banner),
add a scale, or separate multicolour facets (Play Store). Rendering is versioned (`ArtKey.RENDER_VERSION`; directory
`art-r2`): changing it invalidates every cached tile and stale directories (including v0.5.1's `art-v1`) are deleted.

### Type

- **Dot matrix**, drawn rather than loaded from a font file: the wordmark, clock and numerals. `core/DotMatrixFont.kt` holds
  original 5×7 glyphs (0–9, A–Z, `:` `.` `-`). `ui/dot/DotMatrixView` draws every dot in one `drawPoints` call with round
  caps. Wordmark: pitch 3.4 dp, dot 2.6 dp. Clock: pitch 12 dp, dot 9 dp (about 84 dp tall).
- **Matrix clock** (default): every unlit cell of each digit is drawn as a ghost dot (`void_dot_ghost`, same size).
  Separators (`:`) have none. Positions are computed when the minute changes; the cost is one extra `drawPoints` call.
  "Clock dots: Plain" turns them off.
- **Everything else**: system `sans-serif` / `sans-serif-medium` (Roboto on this TV). No bundled or downloaded fonts.
- Sizes (sp): title 24–30, row 17, tile label 15, date 20, menu title 15.

### Layout (dp)

- Safe area: 48 horizontal, 32 top, 28 bottom (about 5% horizontal overscan margin).
- Tile 132×80, radius 12, 12 gap. Six tiles plus gaps = 864 = the width inside the safe area. Focus ring: 4 dp gap, 2 dp stroke.
- Tile sizes (dock only): Compact ×0.85 (112×68), Regular ×1 (132×80, six fit the safe area), Large ×1.15 (152×92, five
  visible, the dock scrolls). Drawer tiles stay Regular.
- Tile styles: **Transparent** (default: no fill, 8% hairline), **Soft** (4% fill), **Solid** (`#1B1B1D`).
- App names in the dock: Focused only (default), Always, Never.
- Dock position: Bottom (default) or Middle (raised 72 dp, centred in the space under the clock).
- Clock block starts 104 dp from the top. Date 22 dp below the clock.
- Drawer: 6-column grid, the same tiles with labels always visible.
- Menu: 340 dp panel, 48 dp rows, radius 16. Settings: 38% heading column, 62% list, 52 dp rows.

### Home regions (exactly four)

1. Wordmark plus red square (top-left).
2. Inputs (only if a TV-input app exists) and Settings line icons (top-right). Disc fills off-white on focus.
3. Clock (system 12/24 h by default, AM/PM shown small and secondary, no seconds, no blinking colon) and date
   (locale's best "EEEE d MMMM" pattern).
4. Dock: installed favourites, then the All apps tile (3×3 dot grid).

### Focus

Focused tile: fill (transparent / 4% / `#1B1B1D`) → `#F5F5F5`, art `#C7FFFFFF` → `#080808`, outer ring, scale 1.06 (Subtle: 1.04), label fades
in below it (dock) or brightens (drawer). Focus never disappears, and parents don't clip it (`clipChildren=false`).
Rows and menu items invert the same way through state-list drawables.

### Motion

| Token | Standard | Subtle |
|---|---|---|
| focus / scale | 140 ms | 120 ms |
| colour | 120 ms (leads scale) | 100 ms |
| drawer in | 200 ms (fade + 24 dp rise) | 180 ms |
| menu in / out | 150 / 120 ms (fade + 0.96→1 scale) | 130 / 110 ms |
| cinema fade out / in | 600 / 180 ms | 600 / 180 ms |

Ease-out (`DecelerateInterpolator(1.6)`). Only transform, alpha and colour change, never layout. Every animation can be
interrupted and retargets from its current value, so held keys never queue animations. **Reduced motion**, either VOID's
setting or the system animator scale set to 0, makes every transition instant. Aura motion is covered in section 5.

**Cinema mode** (off by default; 1, 2, 5 or 10 minutes): after that long without a key press on the home layer, the
wordmark, top controls and dock fade out; clock and date stay. One timer while VOID is resumed, cancelled in `onPause`;
nothing animates while faded. Only navigation keys (D-pad, OK, BACK, MENU) wake it, and that first press is consumed.
Volume, mute, Home, power and media keys pass through untouched. VOID never holds the screen on, so the system
screensaver behaves as before.

### Accessibility

Tiles expose the app name as their content description. Decorative views (dots, marks) are hidden from TalkBack. The clock
announces the time in the system format. Headings are marked as headings (API 28+). Layers underneath (home under
drawer/menu) are hidden from accessibility while covered. There are no hover-only or touch-only actions: every action is
reachable with the D-pad, and the MENU key is an alternative to long-press OK. TalkBack has not been tested.

## 4. v0.6.0 design decisions (current)

Approved with changes from the v0.6.0 proposal; implemented in v0.6.0 and verified on the TV (see `PERFORMANCE.md`, `PROGRESS.md`).
Screenshots: `docs/screenshots/v0.6.0/` (emulator, 1280×720).

| Decision | Status / where |
|---|---|
| Transparent unfocused tiles (default); 8% hairline fades out as the white focus plate fades in | Done, `TileCardView` |
| Soft (4% fill) / Solid (`#1B1B1D`, the v0.5.1 look) | Done, Settings › Appearance › Tile style |
| Ghost dots at 8% (unlit cells, same size, none on `:`) | Done, `DotMatrixFont.unlit`, `DotMatrixView.ghostColor` |
| Seconds line (1×60 dot progress line) | **Deferred** (1 Hz invalidation cost) |
| Optical artwork normalisation (sqrt(ink-box) = 62% of box height, coverage weighting ×0.90–×1.15) | Done, `OpticalSize` |
| Per-package source overrides (icon/banner source, extra scale, facets) | Done; one entry: Play Store (not bundled artwork: trademark) |
| Play Store facets separated by thin gaps instead of a solid triangle | Done, `MonoMask.cutFacets` |
| Automatic stroke erosion | **Deferred**, not needed by the six priority apps |
| Artwork mode in cache identity (MONOCHROME vs ORIGINAL; QUIET shares ORIGINAL's render, filter at draw time) | Done, `ArtKey.renderStyle` |
| Customisable dock: Transparent/Soft/Solid · Compact/Regular/Large · Focused-only/Always/Never · Bottom/Middle · Red accent On/Off | Done, `TileLook`, `HomeActivity.applyAppearance` |
| Quiet colour (original art through a cached 15%-saturation filter at rest; full colour cross-fades with focus) | Done, `TileCardView.drawFull` |
| Cinema mode (default OFF) | Done, `HomeActivity`, `CinemaPolicy` (rules in section 3 Motion) |
| Hardware-accelerated transitions | **Not implemented**: benchmark first (`PERFORMANCE.md` recommendations) |
| Drawer prewarm limited to the first screen (2 rows × 6) | Done, `HomeActivity.prewarmDrawer` |

Defaults: Transparent, Regular, Focused-only labels, Bottom, Red accent on, Matrix clock, Cinema off, Monochrome. Earlier
preferences (favourites, order, hidden apps, artwork, clock format, show clock/date, motion) are read unchanged (new keys only;
unit-tested with a v0.5.1-format store).

Cinema details: a single `Handler.postDelayed` while VOID is resumed; any key press restarts it; `onPause` cancels and restores. No
polling, wake lock or `FLAG_KEEP_SCREEN_ON`. Fades wordmark, top controls and dock (600 ms, instant with reduced motion); clock
and date stay and still update once a minute. It does not activate while the drawer or menu is open, while reordering, or without
window focus. The waking press and its repeats and key-up are consumed so it never launches an app or exits by accident.

Drawer prewarm finding: per tile a monochrome mask 154×85 ALPHA_8 ≈ 13 KB, original colour 176×107 ARGB ≈ 75 KB (computed). The
TV has 13 launchable apps (measured), so a full prewarm costs ≈ 0.17 MiB mono / ≈ 1 MiB colour (LRU cap 3 MiB on low-RAM). Prewarm is
therefore not what kept PSS above 50 MiB.

**Limitations:** Large tiles show five dock tiles and scroll to the sixth (six fit only at Regular/Compact). Middle position is a
fixed 72 dp lift that suits the default clock block. Artwork sizing was tuned on emulator renders of the six priority apps (TV
versions of YouTube/Play Store may differ; the emulator copies of Spotify, Netflix, Prime Video and JioHotstar came from icon-only
local copies of the TV's APKs, git-ignored, never distributed). Quiet colour desaturation is fixed at 85%. Cinema mode fades only
VOID's own chrome; it is not a screensaver and does not dim the panel.

**TV owner checks (observed manually, 2026-12-17):** logos "look good"; cinema mode at 1 min faded, volume worked while faded
without waking VOID, first D-pad press only woke it, YouTube unaffected; Home goes to Google TV as designed; every Appearance option
updates the dock on return; Inputs and Settings buttons open the right screens. **Not checked on TV:** screensaver timing with VOID idle;
app install/removal detection (emulator-tested). Known artwork imperfections: Hoichoi gradient wedge, Play Movies, Media Player; Sony LIV → monogram.

## 5. Aura v0.7.0 architecture

Goal: when music (Spotify first) plays, VOID's own screen shows ambient colour from the album art with subtle edge lighting and
playback controls. Nothing outside VOID changes. Shipped in v0.7.0 as **default off**; the live Spotify provider is present but inactive.

### Components (v0.7.0, local)
- `core/aura/AuraModel` (`AuraMode`, `AuraPalette`, `AuraConfig`, `AuraSurface`), `AuraPolicy` (when Aura may draw: OFF / PREVIEW /
  MUSIC; music needs a genuine Spotify PLAYING state), `AuraPalettes` (Mono, Ember, Tide, Moss, Dusk, Signal), `AuraMath`.
- `core/media/Playback` (`PlaybackState`, `ProviderStatus`, `PlaybackInfo` with `isMock`, `PlaybackProvider`), `MockPlaybackProvider`
  (always `isMock`, source "mock"), `PaletteExtractor` (in-house HSV bucketing over ≤ 24×24 pixels, quiet clamp: sat ≤ 0.6, value ≤ 0.6,
  dark swatch value ≤ 0.18; grey/empty art → fallback; sub-millisecond, estimated; no androidx.palette).
- `platform/media/MediaSessionPlaybackProvider`, `VoidNotificationListener` (ignores every notification, stores nothing; **not in the manifest**).
- `ui/aura/AuraView/Layer/Geometry/Clock` renderer: modes Aura, Wave, Minimal; intensity, speed, colours (album or sample palettes),
  reduced motion; frame pacing about 20 fps from one choreographer callback; invalidate only the edge band.
- `ui/home/AuraController` + `AuraFactory` (the one integration seam): no view or provider exists while off; the labelled preview
  (`void.aura.preview` intent extra, sample colours, BACK ends it) works without any access; the provider reports NEEDS_ACCESS when the
  listener isn't granted. Settings › Aura page; prefs keys `aura*.v1`, default off.
- Rendering rules: nothing allocated in `onDraw`; no full-screen software layer/`saveLayer` per frame; stop on `onPause`, release on
  `onStop`/trim; palette/bitmap work off the main thread; no hardware layer left on after animations.

### Playback detection requirements
- **Measured (read-only, TV):** Spotify (`com.spotify.tv.android`) publishes a `MediaSession` (states PAUSED/ERROR seen, one active
  session; Bluetooth holds 2 more). Android TV Settings has a notification-access screen
  (`com.android.tv.settings/.privacy.NotificationAccessActivity`), so the owner could grant it from the remote.
- **Documented:** `MediaSessionManager.getActiveSessions(ComponentName)` returns other apps' sessions only with the signature permission
  `MEDIA_CONTENT_CONTROL` (impossible) or with an **enabled NotificationListenerService** of the caller (else `SecurityException`).
  `addOnActiveSessionsChangedListener` and `MediaController.Callback` are event-driven (no polling). `isNotificationListenerAccessGranted`
  exists from API 27; on API 26 the provider reads `Settings.Secure enabled_notification_listeners`.
- Notification access can read every notification: privacy-sensitive special access, not accessibility or overlay. VOID's "zero
  permissions" would become "zero permissions + optional notification access". **Owner decision pending.**
- Declaring the service needs `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` on the service only (not a requested permission
  of the app) plus the owner's grant.
- **Rejected:** accessibility monitoring, polling, microphone/audio capture, screen capture, network.
- **Alternatives (unverified):** Spotify broadcast intents (`com.spotify.music.metadatachanged`, `playbackstatechanged`; phone app behind a
  user setting, TV support unknown, no artwork, would need a runtime receiver registered only while VOID is in front); manual palette
  presets; mock-only preview.

### Metadata, artwork, controls
- Via `MediaController` (documented): title, artist, album, duration, state, position + update time + speed (position = last + speed ×
  elapsed, no polling), supported actions, `onMetadataChanged` / `onPlaybackStateChanged` / `onSessionDestroyed`. Which keys the Spotify
  TV app fills: **unverified**. Song titles are personal: record only which fields exist, never values.
- Artwork: `METADATA_KEY_ALBUM_ART` / `ART` Bitmap if embedded (**TV unverified**); `*_ART_URI` is usually https and unusable (no
  network). If absent, palette is null and the neutral/last palette (`PaletteExtractor.FALLBACK`) is kept. The provider keeps one 256 px
  copy and a 24×24 sample, both dropped on `stop()`.
- Controls: `MediaController.TransportControls` (play/pause/next/previous/seek/stop; read `PlaybackState.getActions()` first). Whether
  Spotify TV honours them: **unverified**. Same listener-based access required.
- Spotify Connect: playback on another device probably yields no active session on the TV (**unverified**).

### Rendering and resource expectations
- Ambient gradient: one full-screen view behind content, 2-stop `RadialGradient`, alpha ≤ 30%, redraw on track change. Edge lighting: a
  2–4 dp gradient stroke whose shader matrix rotates slowly (one revolution per 20 s), only while VOID is resumed, music is playing and
  reduced motion is off. Colours clamped to quiet values (sat ≤ 0.6, luminance ≤ 0.35); 600 ms cross-fade on track change.
- No overlay, no `SYSTEM_ALERT_WINDOW`, no window outside VOID's activity; nothing runs when VOID isn't visible; zero interference with
  YouTube, Netflix, Prime Video or HDMI.
- **Low-RAM note (documented, unverified for this TV):** older AOSP (Android Q and below) blocks notification listeners on low-RAM
  devices and Settings hid the notification-access screen there; the restriction appears lifted from Android R, and this TV runs Android 14,
  so it should not apply. But the TCL build is `low_ram=true` (measured), OEM Settings might still hide the screen, and only third-party
  mirrors (not upstream Android 14 source) were read.
- Listener process memory (estimated 15–18 MiB PSS if a separate `:aura`-style process, like `:homekey` measured on the emulator): lesson
  from `:homekey` is to prefer a separate tiny process or bind the listener only while VOID is visible (`requestRebind`/`requestUnbind`,
  **documented, needs verification**). Measured v0.7.0 emulator results: see `PERFORMANCE.md`.

### Manifest snippet needed later (only if the owner approves notification access)
```xml
<service
    android:name=".platform.media.VoidNotificationListener"
    android:exported="true"
    android:label="@string/app_name"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService" />
    </intent-filter>
</service>
```
(The grant itself is done by the owner in TV Settings; `cmd notification allow_listener` only after owner approval.)

### Recommended read-only checks before the owner decides (all unverified/pending)
1. Confirm the notification-access screen opens on the TV (`am start -n com.android.tv.settings/.privacy.NotificationAccessActivity`;
   `dumpsys notification | grep -i "ManagedServices\|listener"`; `cmd notification list_listeners` isn't guaranteed on all builds).
2. With Spotify playing on the TV, read `dumpsys media_session` and record only which metadata keys / art exist (not titles).
3. Repeat with playback via Spotify Connect from a phone.
4. Optionally check whether the Spotify TV app sends metadata broadcasts (would avoid notification access, but no artwork).

## 6. Device facts and constraints

Source: read-only ADB audits on 2026-12-17 (raw dumps in git-ignored `reports/raw/`; identifiers redacted). Everything is **measured**
unless marked otherwise.

The TCL 43S5K runs Android TV 14 with 932 MiB kernel-visible RAM. The launcher uses bounded artwork caches and limits drawer prewarming. The RC833A remote delivered Android colour key codes 183 through 186. VOID handles them only on its own screens.

### Default VOID library
v0.4.0+: the drawer shows YouTube, Spotify, Netflix, Prime Video, JioHotstar, Play Store by default. Live TV, Media Player, Play Games,
Play Movies, YouTube Music, Android Settings and the 4 TCL utilities are hidden in VOID only (one-time migration keeps users' own choices).
Inputs stays on the home Inputs button; Android Settings at the gear → Android settings.

## 7. Closed investigations (conclusions)

- **HOME replacement (closed):** on this firmware the role records VOID but the Home key still resolves to launcherx (priority 2);
  giving VOID the Home key would require disabling launcherx **and** setupwraith, which crashes system_server (`RECOVERY.md`). Never retry.
- **Accessibility Home key (closed, ADR-013):** works for Home delivery but breaks volume hold-to-repeat; not shippable. Option C2 not pursued.
- **Debloat (closed, ADR-011).**
- **Volume/Home long-press feasibility:** time-based Home long-press is feasible (high confidence) but doesn't fix volume; volume hold under option C
  is infeasible without forbidden key injection.

### TV findings for notification access (read-only, measured 2026-12-17)
- `ro.config.low_ram=true`, Android 14. `ACTION_NOTIFICATION_LISTENER_SETTINGS` resolves to the TV Settings notification-access screen.
- Google TV's own `TvNotificationListenerService` is enabled → listeners work on this low-RAM build (third-party grant likely, unproven).
- VOID (ADB-installed): `ACCESS_RESTRICTED_SETTINGS` = allow → the Android 13+ restricted-settings block does not apply.
- Spotify TV publishes a MediaSession with non-null metadata. Keys/artwork not inspected (values are personal).

### Live Spotify colours: music edition (implemented v0.7.1; TV grant awaiting owner)
1. Separate opt-in build: declare `VoidNotificationListener` (BIND_NOTIFICATION_LISTENER_SERVICE on the service only); still zero
   requested permissions. Default remains off; Settings › Aura › Music source explains and opens the system screen.
2. Owner grants access in TV Settings; revocable there at any time (and by uninstalling VOID).
3. Privacy boundaries: the listener ignores every notification (no-op callbacks, nothing stored or logged); only Spotify's
   MediaSession is read, only while VOID is in front; titles/artist are never logged or written to disk; artwork is reduced to a
   24×24 sample for colours, kept in memory only and dropped on pause; no network.
4. Verification on the TV: record only which metadata keys and whether artwork exists; then measure music-mode CPU/PSS.
5. Implemented as Gradle flavors `standard` (default, `BuildConfig.MUSIC=false`, no provider, no service) and `music`
   (`src/music/AndroidManifest.xml` adds only the listener). Same app ID, so prefs carry over. Emulator-verified: a test
   MediaSession delivers PLAYING/PAUSED, title, artist, duration, track change, and nothing after `stop()` (`isMock=false`).

### Spotify on the TV (verified 2026-12-18, music edition)
Spotify publishes an https art link first and a 300×300 bitmap shortly after (VOID loads only bitmaps and local links;
no network). `getMetadata()` unparcels a new Bitmap per call, so artwork identity is size + 16-pixel fingerprint (not
`generationId`). Connect playback to the TV works; when playback moves to another device the TV session state is NONE.
Settings › Aura › Music source shows a privacy-safe diagnostic (`MediaDiagnostics`: field types, art kind/size, colour
source; in memory only).

### Atmosphere (v0.8.0, implemented; earlier proposal notes below)
Contracts (lead): `core/atmosphere/AtmospherePolicy` (sole keep-screen-on rule), `ui/atmosphere/AtmosphereScene`,
`NowPlayingSurface` (UI contract), `core/media/Playback.kt` (`Transport`, advertised `can*` actions, `positionAt`,
`onStatusChanged`). `AtmosphereController` sets/clears the window flag on every input change and always clears it in
onPause/onStop/onDestroy. `CinemaScene` (Home), `NowPlayingScene` → `NowPlayingView` (`ui/atmosphere/nowplaying`).
`NowPlayingActivity` is declared only in `src/music/AndroidManifest.xml` (not exported). `PlaybackHub` shares one
MediaSession reader per process. Debug-only `NowPlayingDemoActivity` (src/debug) renders labelled synthetic media.
Screenshots: `docs/screenshots/v0.8.0/` (1–6 synthetic Now Playing states, 7 Cinema).

#### Proposal notes
Ambient Mode (dreamx Backdrop) starts at `screen_off_timeout` (10 min); the TV has no third-party screensaver picker
(nothing resolves `DREAM_SETTINGS`), so DreamService would need a forbidden secure-setting change — not planned.
Planned instead: `ui/atmosphere` with `AtmosphereController` (sole owner of `FLAG_KEEP_SCREEN_ON`: only for
user-opened Now Playing + genuine PLAYING + animated visuals; cleared on pause/stop/session loss/onPause/onStop/onDestroy;
never with reduced motion; no wake locks) and scenes Cinema (current), NowPlaying, Cinematic (local video via
MediaPlayer + SurfaceView). Details and sequence: `reports/GPT_REVIEW.md`.

### Aura renderers (v0.7.1)
Drawing lives in `ui/aura/AuraRenderer`. `AuraView` (canvas, default) draws into the window; `AuraSurfaceView`
(experimental) draws on its own surface behind a hole in the window on a `VoidAura` thread that exists only while
running and visible, painting the window background under the band. Selected by `AuraFactory.renderer`; debug builds
accept the launch extra `void.aura.renderer=canvas|surface|surface-half` or a run-as file `files/aura_renderer`.
