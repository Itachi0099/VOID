# Package analysis — Phase 3A (read-only evidence)

Date: 2026-12-17 · Device unmodified · **No package has been disabled. This is a review draft, not a change list.**

Evidence sources (all read-only, raw in `reports/raw/pkg-20261217-135941/`, git-ignored):
`dumpsys package <pkg>` for every package (flags, partition, shared UID, requested/declared permissions,
intent filters), `dumpsys diskstats` (per-package code/data/cache bytes), `dumpsys meminfo` (PSS per process),
`dumpsys activity services` (running services), `cmd package query-receivers BOOT_COMPLETED`,
`cmd package query-activities LEANBACK_LAUNCHER` (user-visible apps). Table built by `scripts/pkg_evidence.py`.
No APKs were pulled or decompiled (owner has not decided on reverse engineering).

## Headline findings

1. **Most removable-looking packages aren't running.** Of the TCL/MediaTek/Google extras, only these were resident at
   capture time: launcherx (86 MiB), katniss/Assistant (40 MiB), `com.tcl.ttvs` (19 MiB), Cast `mediashell` (19 MiB),
   `mediatek.tv.service` (10 MiB), remote service (7.5 MiB), `tcl.partnercustomizer` (6.7 MiB), `mediatek.tvinput` (6 MiB),
   mDNS offload (4.8 MiB), Dolby (4.4 MiB). Disabling dormant apps frees **~0 RAM and ~0 CPU**.
2. **Storage gain is limited to `/data`.** Disabling (`pm disable-user`) keeps an updated system app's update and data on
   `/data`; it frees nothing unless data is cleared or updates are removed — both less reversible. The biggest
   `/data` footprints are apps that must stay: YouTube 255 MB, launcherx 227 MB, Cast 209 MB, Netflix 106 MB.
3. **The single largest resource consumer is the stock launcher** (79–86 MiB PSS on screen + 40 MiB coreservices,
   227 MB on `/data`, slow 1.1 s return-home, 21 ms median frames). It can't be disabled until a VOID fallback is proven.
   → Phase 4 (launcher) matters far more for performance than Phase 3 (debloat).
4. **`com.tcl.ttvs` is both telemetry and OTA.** It runs as `android.uid.system` and hosts `BIService`, `TrackDataService`,
   `UsagestService`, `IdentifierService`, `AwarenessService`, `MessageService`, `CoreService` **and** TCL's update
   app (`versionUpdateApp` … `SystemUpdateActivity`, action `android.tcl.mtk.MaualUpdate`). Whole-package disable = likely
   OTA loss → **RED**. Disabling only its telemetry *components* might be possible (`pm disable <pkg>/<component>`) —
   untested, needs its own risk review.
5. **27 packages share `android.uid.system`.** Disabling one of these is higher risk than for a normal app.
6. **Spotify starts itself at boot** (BOOT_COMPLETED receiver) and stays resident (~65 MiB). That's app behaviour,
   not bloat; options (none applied): leave it, or accept it being killed under pressure.

## Preliminary classification (for review)

Counts: 153 packages — 23 APEX modules, 36 /system, 21 /system_ext, 38 /product, 6 /vendor, 28 updated on /data; 0 disabled.
Everything not listed below is **RED by default** (framework, providers, overlays/RROs, connectivity, media, DRM,
input, Bluetooth, permission/package installers, GMS/GSF, Play Store, keychain, etc.).

### RED — never touch (beyond the default set)

| Package | Why (evidence) |
|---|---|
| `com.google.android.apps.tv.launcherx` | Current HOME role; no tested fallback yet |
| `com.google.android.tungsten.setupwraith` | HOME priority 1 recovery activity; setup; declares system-update status permission |
| `com.android.tv.settings` | Settings + `FallbackHome` |
| `com.tcl.ttvs` | Hosts TCL OTA (`versionUpdateApp`); system UID |
| `com.google.android.gms` | Google OTA entry (`SystemUpdatePanoActivity`), Play Services |
| `com.google.android.apps.mediashell` | Google Cast receiver (owner must-keep) |
| `com.google.android.tv.remote.service`, `…googletvremotepairer` | Remote/phone-remote pairing, `AtvRemoteProviderService` |
| `com.mediatek.tv.service` | 21 running services: HDMI/CEC hotkeys, BT reconnect, Dolby Vision, Netflix observer, network monitor |
| `com.mediatek.tvinput` | HDMI and tuner TV input services |
| `com.mediatek.wwtv.tvcenter` | TV/inputs UI ("TurnkeyUi"), holds RECOVERY permission |
| `com.dolby.android.audio.service`, `com.netflix.tokenmanager`, `com.android.tv.mdnsoffloadmanager`, `com.altobeam.mdnsoffloadservice` | Audio, Netflix ESN/DRM, Cast/mDNS while asleep |
| `com.tcl.factory.view`, `mediatek.factorymenu.ui` | Factory/service menus (HOME priority 0, RECOVERY) — recovery tools |
| `com.tcl.partnercustomizer` (see YELLOW note) | Running, system UID — treat as RED until purpose proven |

### YELLOW — optional, but with feature loss or dependencies

| Package | Evidence | Likely loss if disabled | Benefit |
|---|---|---|---|
| `com.google.android.katniss` | 40 MiB resident, 3 services incl. `KatnissVoiceInteractionService`, 4 boot receivers, mic | **Voice remote / Assistant / search** — owner must-keep | ~40 MiB RAM |
| `com.google.android.apps.tv.dreamx` | Ambient-mode screensaver, started on idle (seen in logs) | Ambient mode; system falls back to basic dream | 0 MiB idle, ~80 MiB while screensaver runs. **Better lever: a settings change, not a package change** |
| `com.google.android.videos` (Google TV app) | User-visible, 3 boot receivers, 34 MB | Purchases/library; launcherx may link to it | Small |
| `com.google.android.youtube.tvmusic` | User-visible stub (2.8 MB) | YouTube Music | ~0 |
| `com.tcl.partnercustomizer` | 6.7 MiB resident, system UID, requests START_CHECK_SYSTEMUPDATE | Unknown — possibly launcher partner rows/app pinning | 6.7 MiB |
| `com.google.android.feedback`, `com.android.tv.feedbackconsent` | Not running | Bug-report/feedback flows | ~0 |

### GREEN candidates — understood, optional, low impact (but also **low benefit**)

| Package | Evidence | Benefit |
|---|---|---|
| `com.tcl.browser` | User-visible browser; not running; adid/location/mic perms; 34.7 MB on /data | ~0 RAM; storage only if update removed |
| `com.google.android.play.games` | User-visible; not running; 19 MB | ~0 RAM |
| `com.mediatek.MtkDemo`, `fusion.android.tv.demo` | Store/demo-mode packages; not running; 0 MB | ~0 — only worth it if found running |

### UNKNOWN — need owner identification or deeper evidence

| Package | What we know | Next evidence |
|---|---|---|
| `com.tcl.waterfall.overseas` | User-visible app (`.main.MainActivity`), AD_ID, internet, 60 MB on /data, requests START_CHECK_SYSTEMUPDATE | Owner: what is its label in Apps? Does Google TV show TCL content rows? |
| `com.tcl.guard` | User-visible (`mainmenu.splashpage.StartActivity`), system UID, usage-stats | Owner: label/purpose |
| `com.tcl.suspension` | User-visible, system UID, usage-stats | Owner: label/purpose |
| `com.tcl.messagebox` | System UID, boot receiver, overlay; also a service inside ttvs | Is it TCL notifications/ads? |
| `com.tcl.logkit` | Boot receiver, reboot + usage perms, overlay | Diagnostics/log upload? |
| `com.tcl.useragreement`, `com.tcl.keyhelp`, `com.tpa.kb` | `tpa.kb` runs on every wake (`AwakeReceiver`/`AwakeService`) | Purpose |
| `com.android.adservices.api`, `ondevicepersonalization`, `federatedcompute` | APEX modules (Privacy Sandbox) | APEX modules can't be disabled normally — likely leave |

## Proposed next steps (no action without approval)

1. Owner identifies UNKNOWN user-visible apps by their names in Settings → Apps.
2. Settings-level levers before package changes (each needs approval; all reversible in Settings):
   ambient mode → off or basic, Google TV "Apps only mode" (hides recommendation rows, if offered on this build),
   usage & diagnostics → off, ads personalisation → off.
3. If package changes are still wanted: first batch = GREEN candidates only, applied with
   `pm disable-user --user 0 <pkg>`, restored with `pm enable <pkg>`, each with before/after measurements.
   Expected benefit is honestly near zero for RAM/CPU; it's mainly about decluttering the Apps list.
4. Investigate (read-only) whether ttvs telemetry *components* can be disabled separately from its OTA components.
