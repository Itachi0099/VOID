# Performance baseline

Stock configuration, no modifications. Labels: **M** = measured by script · **O** = manual observation · **E** = estimate.

## Run 1 — passive idle (2026-12-17 13:12, uptime ~25 min)

Command: `scripts/benchmark.sh idle 6 10` (6 samples × 10 s). Foreground: Settings (not the home screen).

| Metric | Median | Range | Type |
|---|---|---|---|
| CPU busy, all 4 cores | **6.35%** | 6.2–6.7% | M |
| MemAvailable | **316 MiB** | 314–324 | M |
| Swap (zram) used | 269 MiB | 269–286 | M |
| launcherx PSS (UI process, backgrounded) | **51.1 MiB** | 48.0–51.3 | M |
| launcherx:coreservices PSS | **47.5 MiB** | 45.8–47.5 | M |
| `/data` free | 1.3 GiB (1,432,828 KiB) | — | M |
| ADB shell round-trip | median 61 ms (44–74, n=15) | — | M |

Caveats: the sampler adds load (`dumpsys` between windows; ~0.4% shell during the window). A home-screen-idle
run is still needed for a like-for-like launcher comparison.

## Run 2 — active, owner-approved (2026-12-17 13:17–13:33)

Method: `scripts/benchmark.sh <mode>` over ADB (`input keyevent`, `am force-stop`, `am start -W`). No persistent changes.
Launch times are `am start -W` **TotalTime = time to first drawn frame** (often a splash screen), not time until content is usable.

### Home screen idle (launcherx in foreground; `home-idle 6 10`)

| Metric | Median | Range | Type |
|---|---|---|---|
| CPU busy, 4 cores | **8.85%** | 8.5–32.5% (one spike while rows loaded) | M |
| MemAvailable | 283 MiB | 278–303 | M |
| launcherx PSS (foreground) | **79.0 MiB** | 67.5–84.5 | M |
| launcherx:coreservices PSS | 39.6 MiB | 39.6–42.1 | M |

### Home screen rendering during D-pad sweeps (`jank 3`; 3 rows × 8 right/8 left at 350 ms, n=3 runs, ~990 frames each)

| Metric | Median | Type |
|---|---|---|
| Janky frames (Android's metric) | 0.91% | M |
| Frame time p50 / p90 / p95 / p99 | **21 / 28 / 30 / 34 ms** | M |

p50 above the 16.7 ms budget means the stock home screen renders at roughly 35–48 fps while navigating.
"Janky" stays low because Android 12+ counts only deadline misses that cause a visible stall.

### App launch (n=5 each; cold = after `am force-stop`, warm = relaunch from Home without stopping)

| App | Cold median (range) | Warm median (range) | Warm state |
|---|---|---|---|
| YouTube | **1810 ms** (1704–2112) | **485 ms** (325–778) | WARM (activity recreated) |
| Spotify | **2038 ms** (1787–3012) | **317 ms** (248–362) | HOT |
| Netflix | **1775 ms** (1585–2110) | **259 ms** (163–477), n=4 — 1 run returned no timing | HOT |
| Prime Video | **2680 ms** (2407–4004) | **158 ms** (127–4053; first warm run was an outlier) | HOT |

The first cold run is consistently the slowest (2.1–4.0 s): page cache and zram state after previous app.

### Return to home from YouTube (`am start` HOME intent ≈ Home button; n=5)

Median **1136 ms** (1081–1197), launch state HOT (launcherx process already alive). Slow for a resident app —
likely launcherx re-binding rows/content on resume. Key comparison target for VOID.

### Spotify ↔ YouTube switching (`switch 4`; Spotify idle, not playing)

| Metric | Result |
|---|---|
| Spotify relaunch median | 1152 ms (752–1455), HOT |
| YouTube relaunch median | 1078 ms (824–1925), WARM |
| Other app still alive after each switch | **8/8 yes** |
| MemAvailable during switching | 179–223 MiB |

Relaunching while the other app is resident is 3–4× slower than a warm launch from the home screen (memory pressure;
the outgoing app must be paused/trimmed). Retention with **Spotify actively playing** was not tested.

## Run 3 — standby/wake and one controlled reboot (owner present, 2026-12-17 13:41–13:58)

Tools: `scripts/powerwatch.sh` (passive, 1 s ADB/TCP monitor) + on-device `logcat -b events` timestamps (authoritative).
Standby on this firmware is MStar suspend-to-RAM (`ro.vendor.mstar.str.enable=user_mode`).

### Standby → wake (n=1, short standby)

| Event | Time | Δ | Type |
|---|---|---|---|
| Ambient mode (`dreamx`) started on its own (idle) | 13:42:22.7 | — | M |
| Power key (standby) | 13:43:01.79 | — | M |
| Screen off (`screen_toggled 0`) | 13:43:02.54 | **0.75 s** | M |
| Power key (wake) | 13:43:24.38 | 22.6 s wall, ~13 s actually suspended (uptimeMillis gap) | M |
| Screen on (`screen_toggled 1`) | 13:43:24.41 | **0.02 s** | M |
| launcherx `HomeActivity` resumed | 13:43:25.12 | **0.73 s** | M |
| Picture visible to owner | — | ~3 s (panel/backlight) | O |
| ADB reachable from Mac | ~13:43:28 | ~3.6 s, **same TLS port, no action needed** | M |

After wake: Wi-Fi enabled; Bluetooth service restarted by the system (new pid) and BT remote `BT_RC833A` reconnected;
Spotify, launcherx, Cast (`mediashell`), Assistant and remote service all retained; MemAvailable 277 MiB (282 before).
**Limitation:** only ~13 s of real suspend. Longer standby (minutes–hours) may behave differently (Wi-Fi/ADB drop).

### Reboot (`adb reboot`, n=1)

| Milestone | Wall time | From command | Type |
|---|---|---|---|
| `adb reboot` | 13:45:51.98 | 0 | M |
| Kernel start (now − `/proc/uptime`) | 13:46:00.53 | **8.6 s** (shutdown) | M |
| Boot animation start (`sys.bootanim.anim_1`) | 13:46:13.18 | 21.2 s | M |
| Boot animation end ≈ first home frame | 13:46:41.03 | **49.1 s** | M |
| `BOOT_COMPLETED` broadcast | 13:47:06.34 | **74.4 s** (65.8 s after kernel start) | M |
| TCL deferred boot work (`tcl.sys.intent.action.DELAY_BOOT_COMPLETED`) | 13:50:31.66 | 279.7 s | M |

Post-boot: MemAvailable 331 MiB, zram already holding ~285 MiB; launcherx PSS 62 MiB (+35 MiB swapped);
**Spotify auto-starts at boot** (via its BOOT_COMPLETED receiver); launcherx started an account re-verification activity
(`ACTIVE_ACCOUNT_REAUTH`) at +2.7 min and a profile chooser at +9 min.

**ADB after reboot:** Wireless debugging was **turned off by the system** (Android resets `adb_wifi_enabled` at boot);
owner re-enabled it. Pairing persisted (no code needed). New TLS port, and the TV did **not** advertise
`_adb-tls-connect` over mDNS until the port was entered manually — after that, mDNS advertising resumed. Port 5555 closed after reboot.

Functional check after reboot (launched via `am start`, 9 s each): YouTube, Spotify, Netflix, Prime Video, Play Store,
Settings → all reached their main activity, process alive, 0 crash-buffer entries. Wi-Fi on, Bluetooth on, BT remote +
IR receiver + TV keypad registered. Owner confirmed Netflix and YouTube playback and voice search work normally (manual observation). **Not verified:** HDMI-CEC.

## VOID v0.1.0 / v0.2.0 — emulator only (2026-12-17)

**These are not TV measurements.** Android TV 14 emulator, arm64, 2 GB RAM, software GPU (swiftshader), 1280×720 @ 213 dpi.
Release build (R8) signed with the local debug key for the emulator.

| Metric | v0.1.0 | v0.2.0 | Method |
|---|---|---|---|
| Release APK | 149,029 B | 168,470 B (unsigned) | `ls` |
| Cold start to first frame (`am start -W`, n=3) | 153 / 170 / 178 ms | 149 / 149 / 145 ms | after `force-stop` |
| Total PSS, idle on home 10 s after launch | 25,124 KB | 26,708 KB | `dumpsys meminfo` |
| CPU while idle on home | 1 tick / 30 s | 1 tick / 60 s | `/proc/<pid>/stat` utime+stime (1 tick = 10 ms) |
| Frames during 20 D-pad moves | — | 200 frames, p50 17 / p90 18 / p99 20 ms | `gfxinfo` (software GPU: not comparable) |
| App discovery (debug build) | 8 ms for 4 apps | — | VOID log |

### VOID v0.2.0 on the TV — measured 2026-12-17 15:33–15:41 (release build, owner's key, ordinary app)

| Metric | launcherx baseline (run 2) | VOID target | **VOID on TV (measured)** | Method |
|---|---|---|---|---|
| Foreground PSS | 79 MiB | < 50 MiB (stretch 30–40) | **51.1 MiB** median n=6 (52.4 MiB single breakdown) ✗ by about 1–2 MiB | `benchmark.sh home-idle 6 10`, `dumpsys meminfo` |
| — of which private dirty | — | — | 8.1 MiB | `dumpsys meminfo` |
| — of which code (`.so` clean, private) | — | — | 27.5 MiB code, 22.9 MiB private-clean `.so` | `dumpsys meminfo` |
| System CPU busy, app idle in foreground | 8.85% | — | **6.75%** (median n=6) | `home-idle` (whole TV) |
| VOID's own CPU while idle | — | < 5% | **4 ticks / 60 s ≈ 0.07% of one core** ✓ | `/proc/<pid>/stat` |
| Frame p50 / p90 / p95 / p99 during D-pad | 21 / 28 / — / 34 ms | ≤ 16.67 / < 22 ms | **11 / 12 / 13 / 46 ms** ✓ | `benchmark.sh jank 3` (n=3, ~355 frames each) |
| Janky frames | 0.91% | — | **0.85%** | same |
| Cold start (`am start -W`, after force-stop) | — | — | 2686 (first ever) / 1487 / 1313 ms | n=3 |
| Hot return to VOID (after Home) | return-home 1136 ms | < 500 ms (as HOME) | **111 / 131 / 132 / 134 / 146 ms** ✓ | n=5, `am start -W` |
| App discovery, 20 apps (main thread) | — | — | 609 / 278 / 226 ms | VOID log |
| APK | — | < 10 MB | 181,893 B signed ✓ | `ls` |

Notes:
- The jank pattern differs from launcherx: row 1 is the dock, DOWN opens VOID's drawer and rows 2–3 are drawer rows. Every
  run starts from a fresh launch. The p99 (46 ms) is most likely the drawer's first artwork load (estimated, not profiled).
- The 22.9 MiB of private-clean `.so` pages are file-backed and reclaimable. **Assumption (not verified, no root to
  read smaps):** they are mostly the Mali GPU driver, loaded by any hardware-rendered app, and attributed to VOID because
  it was the only GPU client in the foreground.
- As an ordinary app VOID adds to memory use: launcherx stays resident (73.8 MiB PSS, measured during the VOID run).
  A system-wide saving needs VOID as HOME (separate approval).

### Planned comparison on the TV (after install approval)

| Metric | launcherx baseline (measured, run 2) | VOID target (brief) | VOID on TV |
|---|---|---|---|
| Foreground PSS | 79 MiB (+ about 40–47 MiB coreservices) | < 50 MiB (stretch 30–40) | not measured |
| Home idle CPU | 8.85% | < 5% | not measured |
| Frame p50 / p90 during D-pad | 21 / 28 ms | ≤ 16.67 / < 22 ms | not measured |
| Return-home from YouTube | 1136 ms | < 500 ms (as HOME) | n/a until HOME (BACK-to-VOID measurable) |
| APK size | — | < 10 MB | 168 KB ✓ (local) |

Method: the same `scripts/benchmark.sh` modes, with VOID in the foreground (`home-idle`, `jank`), and launching apps from VOID.

## Not yet measured

| Metric | Planned method | Why pending |
|---|---|---|
| Long standby (≥ 10 min) → wake, ADB behaviour | `powerwatch.sh` + owner | needs time |
| Retention while Spotify is playing | `switch` with playback started | needs owner to start music |
| Remote responsiveness | `getevent` timestamps vs. frame present — or manual stopwatch | needs physical remote |
