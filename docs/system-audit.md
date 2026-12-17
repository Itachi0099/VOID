# System audit — TCL 43S5K

Read-only. Source: `scripts/audit.sh` 2026-12-17; device uptime ~24 min at audit, Settings app in foreground.

## Operating system

| Item | Value |
|---|---|
| Android | 14, API 34 (`first_api_level=34`) |
| Build | `TCL/G13_2K_GB/G13:14/UKN2.241110.001/AU13:user/release-keys`, built 2026-09-09 |
| Security patch | 2026-06-01 |
| Reference platform | MediaTek `neocola2023` |
| Verified boot | `green`; `ro.secure=1`, `ro.debuggable=0` (production build; no root shell) |
| Shell identity | uid 2000 (`shell`) |
| OTA | `persist.sys.tcl.fota=true` (TCL FOTA present), `update_engine` running |
| Users | user 0 (owner, running) and **user 10 `new_user` (exists, not running)** — origin unknown; do not touch |

## ADB on this firmware

- Wireless debugging (TLS pairing) works. The TLS **port changes** (seen 33465 → 33215); `scripts/lib.sh` rediscovers it via mDNS.
- **Legacy TCP ADB on port 5555 is also active** (`service.adb.tcp.port=5555`, advertised as `_adb._tcp`). Still needs on-screen RSA approval, but it's an extra LAN-exposed endpoint. Not used by this project.

## HOME / launcher

`cmd package query-activities -c HOME`:

| Priority | Activity | Notes |
|---|---|---|
| **2** | `com.google.android.apps.tv.launcherx/.home.HomeActivity` | Google TV launcher; **current HOME role holder** |
| 1 | `com.google.android.tungsten.setupwraith/.RecoveryActivity` | Setup/recovery fallback — RED |
| 0 | `com.tcl.factory.view/.tv.FactoryTvActivity` | TCL factory menu — RED |
| -1000 | `com.android.tv.settings/.system.FallbackHome` | Last-resort fallback — RED |

`cmd role get-role-holders android.app.role.HOME` → `com.google.android.apps.tv.launcherx`.

**Implication for Phase 4 (hypothesis, not tested):** a third-party HOME activity gets priority 0 and
Google TV has no "Default home app" chooser in Settings, so installing VOID alone will not make it the
Home-button target. Candidates to evaluate in Phase 4: `cmd role add-role-holder` (may be refused for
shell or reset by the system), an AccessibilityService that intercepts the Home key, or leaving launcherx as
HOME and making VOID the app it opens. Each has trade-offs; none tried yet.

## Memory snapshot (measured, Settings in foreground)

`dumpsys meminfo` summary: Total 932 MiB · Used ~912 MiB (711 MiB PSS + 201 MiB kernel) ·
"Free" ~230 MiB (45 MiB cached PSS + 152 MiB kernel cache + 34 MiB truly free) · GPU dmabuf 53 MiB ·
ZRAM 37 MiB physical holding 280 MiB.

Largest processes by PSS:

| PSS | Process | Note |
|---|---|---|
| 103 MiB | `system_server` | core OS — RED |
| 65 MiB | `com.spotify.tv.android` | cached in background |
| 65 MiB | `com.google.android.gms` | Play Services — RED |
| 48 MiB | `launcherx` (activities) | Google TV home |
| 46 MiB | `launcherx:coreservices` | Google TV home backend |
| 48 MiB | `com.android.tv.settings` | foreground at audit time |
| 31 + 22 MiB | `com.google.android.katniss` `:interactor`, `:search` | Assistant / voice search |
| 26 MiB | `com.android.systemui` | |
| 19 MiB | `com.tcl.ttvs` | TCL service, purpose UNKNOWN |
| 17 MiB | `com.google.android.youtube.tv.recommendations` | YouTube's home-row content provider |
| 16 MiB | `com.google.android.apps.mediashell` | Google Cast receiver — RED (preserve) |
| 15 MiB | `dtv_svc_eu` | MediaTek broadcast TV service |
| 8 MiB | `com.tcl.partnercustomizer` | TCL launcher customisation |

**Observation:** the stock home experience (launcherx ×2 + YouTube recommendations) costs ~110 MiB PSS
on a device with ~230–320 MiB available. That is the main target for a lighter launcher. Note that
replacing the UI doesn't free launcherx:coreservices unless launcherx stops running, which the safety rules
forbid until a fallback is proven.

LMK: low-RAM tuning (`Tuning: 128 (large 224), oom 80 MiB, restore limit 26 MiB (low-ram)`),
`ro.lmk.use_new_strategy=true`, `thrashing_limit=70`, `swap_free_low_percentage=1`.

## Packages

153 packages: **146 system**, **7 user-installed**, **0 disabled**.

User-installed: Spotify, Google TV (Play Movies), SonyLIV, MX Player TV, Zee5 (`com.graymatrix.did`),
JioHotstar (`in.startv.hotstar`), Hoichoi.

Preinstalled streaming apps are **system packages** (YouTube `com.google.android.youtube.tv`,
YouTube Music, Netflix `com.netflix.ninja`, Prime Video `com.amazon.amazonvideo.livingroom`) — must be
preserved.

Vendor/manufacturer groups (classification deferred to Phase 3 — **no conclusions drawn from names**):

- **TCL:** `browser`, `factory.view`, `guard`, `keyhelp`, `logkit`, `messagebox`, `partnercustomizer`,
  `suspension`, `ttvs`, `useragreement`, `waterfall.overseas`, overlays; `com.tpa.kb`.
- **MediaTek / MStar:** `tv.service`, `tvinput`, `wwtv.*` (tvcenter, mediaplayer, setup), `MtkDemo`,
  `factorymenu.ui`, `mstar.android.tv.disclaimercustomization`, `fusion.android.tv.demo`.
- **Google TV:** `launcherx`, `dreamx` (ambient mode), `katniss` (Assistant), `tv.remote.service`,
  `googletvremotepairer`, `mediashell` (Cast), `setupwraith`, `play.games`, `feedback`, `tts`,
  `inputmethod.latin`, `talkback`, `partnersetup`.

**Boot-completed receivers:** 160 across ~40 packages. Largest: `mediatek.tv.service` (9),
`permissioncontroller` (8), `katniss` (4), Google TV / Play Movies (3), plus 1–2 from each user streaming app.

## Idle CPU attribution (measured, 10 s window)

Total busy ≈ 6% of 4 cores (from `/proc/stat`); per-process `/proc/<pid>/stat` accounts for ~2.5%:
MediaTek `cpu_audio` 0.5%, kernel worker `OP1_IRQ_WQ` 0.45%, my own sampling shell 0.4%, Spotify (background) 0.3%,
`irq/42-scaler` 0.2%, `dtv_svc_eu` 0.2%, HWC binder 0.2%. The remaining ~3.5% is unattributed (short-lived
processes and interrupt/softirq time not charged to any pid). Note: this measurement wrote and deleted two
temp files in `/data/local/tmp`.
