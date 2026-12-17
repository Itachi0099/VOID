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

## Not yet measured (need owner presence or TV input)

| Metric | Planned method | Why pending |
|---|---|---|
| Idle CPU/mem **on home screen** | `benchmark.sh idle` after pressing Home | sends a key event |
| Home-screen frame times / jank | `dumpsys gfxinfo <launcher> reset` → D-pad sweep via `input keyevent` → `dumpsys gfxinfo` | sends input |
| App cold / warm launch (YouTube, Spotify, Netflix, Prime) | `am force-stop` + `am start -W` ×5, median `TotalTime`; warm = relaunch without stop | interrupts playback, changes screen |
| Return to home | `input keyevent HOME` + launcher `Displayed` time in logcat | sends input |
| Spotify ↔ YouTube switch, background retention | launch alternately, check if process survived (`pidof`) | sends input |
| Remote responsiveness | `getevent` timestamps vs. frame present — or manual stopwatch | needs physical remote |
| Cold boot to interactive | `adb reboot` + poll `sys.boot_completed` + launcher displayed | reboot needs approval |
| Wake from standby | owner presses Power; `dumpsys power` timestamps | physical action |
