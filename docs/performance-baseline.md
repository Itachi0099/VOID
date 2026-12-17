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

## Not yet measured

| Metric | Planned method | Why pending |
|---|---|---|
| Retention while Spotify is playing | `switch` with playback started | needs owner to start music |
| Remote responsiveness | `getevent` timestamps vs. frame present — or manual stopwatch | needs physical remote |
| Cold boot to interactive | `adb reboot` + poll `sys.boot_completed` + launcher displayed | reboot needs approval |
| Wake from standby | owner presses Power; `dumpsys power` timestamps | physical action |
