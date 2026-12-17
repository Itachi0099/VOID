# HANDOFF #1 — Phases 0–1 complete, Phase 2 mostly complete, Phase 3A evidence draft

Date: 2026-12-17 · Author: Claude Code · Reviewer: GPT · Repo: local only (not published)

## 1. Completed work

- Mac environment checked; nothing installed (adb 37.0.3 already present via Homebrew).
- VOID repo scaffolded with docs, `.gitignore` excluding raw dumps, `.device`, keys, backups.
- Wireless ADB: owner enabled Developer Options + Wireless debugging; Mac paired by 6-digit code; connection verified.
- Scripts: `connect.sh` (pair/connect/check), `lib.sh` (device selection with mDNS port rediscovery),
  `audit.sh` (read-only dump, 41 commands, 12 s), `benchmark.sh idle` (passive sampler).
- Read-only audit written up: `docs/hardware-audit.md`, `docs/system-audit.md`.
- Passive baseline: `docs/performance-baseline.md`.

## 2. Discovered hardware (all measured)

MediaTek **MT9221-Lite** (mt5867), 4× Cortex-A55 @ ≤1.5 GHz (ondemand), **32-bit-only OS** (armeabi-v7a,
zygote32, armv7l kernel 5.15). Mali-G31, GLES 3.2. **932 MiB** RAM visible, `ro.config.low_ram=true`,
700 MiB zram (MediaTek `mzc_hybrid_async`). `/data` 4.0 GiB, 1.3 GiB free. Panel 1080p60 only;
**Android UI renders at 1280×720**, density 213 (960×540 dp). Google TV, Android 14 / API 34, patch 2026-06-01.

## 2b. Phase 3A summary (read-only)

See `docs/package-analysis.md`. Most removable-looking vendor packages are **not running** → disabling them frees
~0 RAM/CPU. `/data` storage is dominated by must-keep apps. `com.tcl.ttvs` (system UID) bundles TCL telemetry
(BI, TrackData, Usagest, Identifier) **and** TCL OTA → RED. The stock launcher is the biggest consumer by far, so
Phase 4 offers more than Phase 3. Settings-level levers (ambient mode, diagnostics, ad personalisation) are proposed
before any package change.

## 3. Current device state

Unmodified except owner-made Developer Options + Wireless debugging. 0 packages disabled.
The audit created and deleted two temp files under `/data/local/tmp` (CPU sampling).

## 4. Commands executed on the TV

Only read-only commands: `getprop`, `cat /proc/*` and `/sys/*` reads, `dumpsys` (meminfo, cpuinfo,
activity, display, SurfaceFlinger, diskstats, jobscheduler, power, media_session), `pm list`,
`cmd package query-activities/resolve-activity/query-receivers`, `cmd role get-role-holders`, `wm size/density`
(no args), `top`, `ps`, `df`. Full list: `scripts/audit.sh`, `scripts/benchmark.sh`.

## 5. Files created

README, CLAUDE, PROGRESS, RECOVERY, DECISIONS, ROADMAP, CHANGELOG, ARCHITECTURE (stub), HANDOFF,
`docs/{hardware-audit,system-audit,performance-baseline}.md`, `scripts/{connect,lib,audit,benchmark}.sh`.

## 6. Measurements (passive, Settings in foreground; n=6×10 s)

Idle CPU 6.35% of 4 cores · MemAvailable 316 MiB · zram 269 MiB used · launcherx 51 MiB + coreservices 47.5 MiB PSS.
Stock home stack (launcherx ×2 + YouTube recommendations) ≈ 115 MiB PSS.

Active run (owner-approved, 2026-12-17): home-screen idle CPU 8.85%, launcherx 79 MiB PSS in foreground;
home D-pad frame time p50/p90/p99 = 21/28/34 ms (below 60 fps); cold launch medians YouTube 1810, Spotify 2038,
Netflix 1775, Prime 2680 ms; warm 485/317/259/158 ms; **return-to-home 1136 ms** although launcherx is resident;
Spotify↔YouTube switching retained both apps 8/8, relaunch ~1.1 s, MemAvailable 179–223 MiB.
Standby/wake (short, n=1): screen off 0.75 s after Power, home resumed 0.73 s after wake, ADB back on same port
in ~3.6 s, all apps/BT/Wi-Fi retained. Reboot (n=1): shutdown 8.6 s, first home frame 49 s, BOOT_COMPLETED 74 s,
TCL delayed boot work at 280 s. Post-reboot app launch check: 6/6 OK.
Full tables: `docs/performance-baseline.md`.

## 7. Risks discovered

1. **Launcher replacement may be hard.** launcherx is the HOME role holder at priority 2; no Default-Home
   chooser on Google TV. Untested whether shell may change the HOME role.
2. **32-bit only.** Any dependency shipping only arm64 native libraries will fail to install.
3. **Tight memory.** ~230–320 MiB available; LMK low-RAM tuning. Streaming apps will be evicted when switching.
4. **Port 5555 legacy ADB open** on the LAN while debugging is on.
5. Disabling system packages **won't free `/product`** space (read-only partitions). Recoverable storage is
   limited to `/data` (updates, data, caches).
6. Unexplained secondary user `10 (new_user)` exists.

## 8. Unexpected findings

- Wireless debugging is reset to off at every boot; afterwards the mDNS connect service isn't advertised until a manual connect.
- Spotify auto-starts at boot; TCL sends a private `DELAY_BOOT_COMPLETED` ~4.7 min after boot (deferred vendor work).
- launcherx raises an account re-verification activity ~2.7 min after boot.

- Return-to-home takes ~1.1 s even with launcherx resident (HOT) — slower than a warm YouTube launch.
- Stock home screen frame p50 21 ms: navigation is below 60 fps even though "janky frames" reads <1%.
- UI plane capped at 720p by `ro.surface_flinger.max_graphics_*` — explains soft UI text; benefits VOID's memory budget.
- ~3.5% of idle CPU isn't attributable to any pid as shell (interrupt/softirq/short-lived work).
- Wireless-debugging TLS port changed within minutes without any toggle by me.

## 9. Decisions requiring review

- D-001 (defer SDK install), D-002 (raw dumps never committed), D-003 (`pm disable-user` only) — see DECISIONS.md.
- Whether to keep Wireless debugging/5555 on between sessions (security vs. convenience).
- Whether to do limited, read-only static analysis of pulled APKs (launcherx Home handling, TCL services) to
  answer Phase 3/4 questions — owner deciding. Firmware-level reverse engineering is ruled out by the safety rules.
- Order of Phase 4 HOME strategies to test (role change vs. accessibility Home-key interception vs. launcherx kept as HOME).

## 10. Recommended next steps

1. Retention test with music actively playing; repeat runs at a different uptime to check variance.
2. Standby/wake and reboot tests (also verifies ADB reconnection behaviour).
3. Phase 3: per-package evidence (`dumpsys package`, services, receivers, PSS, `/data` footprint) for TCL,
   MediaTek and Google TV extras → GREEN/YELLOW/RED/UNKNOWN table. No changes until approved.
4. Phase 4 prep: install JDK 17 + Android cmdline-tools only when the PoC starts.

## 11. Open technical questions

- Can `cmd role add-role-holder android.app.role.HOME` be run as shell on this build, and does it persist across reboot / OTA?
- Does pressing Home route through launcherx regardless of role (Google TV often hard-codes this)?
- What are `com.tcl.ttvs`, `com.tcl.waterfall.overseas`, `com.tcl.logkit`, `com.tcl.suspension` (19 MiB `ttvs` running)?
- Is the physical eMMC 8 GB? (block device sizes not readable as shell.)
- Where does user 10 come from?
